<div align="center">

# opkode

**Type-safe, zero-overhead Kotlin toolkit and structured DSL over [OW2 ASM](https://asm.ow2.io/)**

[![CI](https://img.shields.io/github/actions/workflow/status/gate-guardian/opkode/ci.yml?branch=main&label=CI)](https://github.com/gate-guardian/opkode/actions/workflows/ci.yml)
[![API Docs](https://img.shields.io/badge/API%20Docs-Dokka-0284c7)](https://gate-guardian.github.io/opkode/)
[![Maven Central](https://img.shields.io/maven-central/v/dev.gateguardian.opkode/opkode-core?label=Maven%20Central&color=2563eb)](https://central.sonatype.com/namespace/dev.gateguardian.opkode)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2+-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![JVM](https://img.shields.io/badge/JVM-8+-0f766e)](https://openjdk.org/)
[![ASM](https://img.shields.io/badge/ASM-9.11.1-475569)](https://asm.ow2.io/)
[![License](https://img.shields.io/badge/License-MIT-64748b)](LICENSE)

[Why opkode](#why-opkode) &nbsp;|&nbsp; [Installation](#installation) &nbsp;|&nbsp; [Quick Start](#quick-start) &nbsp;|&nbsp; [Workflows](#workflows) &nbsp;|&nbsp; [Modules](#modules) &nbsp;|&nbsp; [Compatibility](#compatibility) &nbsp;|&nbsp; [API Docs](https://gate-guardian.github.io/opkode/)

</div>

---

**opkode** brings `java.lang.classfile`-inspired type safety and idiomatic Kotlin ergonomics to [OW2 ASM](https://asm.ow2.io/)—without sacrificing Java 8+ runtime compatibility, streaming visitor throughput, or direct interoperability with ASM's `ClassVisitor` and `ClassNode` APIs.

## Why opkode

- **Zero-Overhead Value Types** — Validated `InternalName`, `TypeDescriptor`, `MethodDescriptor`, and JVMS-isolated access flag sets (`ClassAccess`, `MethodAccess`, `FieldAccess`) compile down to inline values, preventing descriptor typos and flag collisions (`ACC_VOLATILE` vs `ACC_BRIDGE`) at compile time.
- **Structured Bytecode & Class DSL** — Generate classes, interfaces, records, enums, annotations, and modules with `by param` / `by local` slot delegates, `reified` instruction overloads, and structured `ifThenElse`, `whileLoop`, `intSwitch`, and `tryCatch` blocks backed by Kotlin `callsInPlace` contracts.
- **Non-Reflective Frame Resolution** — `ClassHierarchyResolver` and `HierarchyClassWriter` compute stack map frames directly from class headers and byte streams, avoiding `ClassWriter.getCommonSuperClass`'s `Class.forName` failures on unloaded or cross-loader hierarchies.
- **Declarative Tree Pattern Matching** — `opkode-tree` layers mutation-safe traversal, `RangePreservation`-aware range rewriting, `JSR`/`RET` inlining, and `InsnMatcher` 2.0 (named captures + basic-block boundaries) over `asm-tree`.

| Capability | Raw OW2 ASM | JDK ClassFile API (JEP 484) | opkode |
| :--- | :--- | :--- | :--- |
| **Minimum Runtime JDK** | Java 8+ | Java 24+ | **Java 8+** |
| **Descriptors & Access Flags** | Raw `String` & `Int` bitmasks | Strongly typed JDK interfaces | **Inline Kotlin `value class`es & isolated flag sets** |
| **Control Flow & Local Slots** | Manual `Label`s & `J`/`D` slot math | `CodeBuilder` block helpers | **Inline DSL (`ifThenElse`, `whileLoop`, `intSwitch`, `tryCatch`) + `by param` / `by local`** |
| **Offline Frame Computation** | Reflective `Class.forName` by default | Built-in `ClassHierarchyResolver` | **Non-reflective `ClassHierarchyResolver` & `HierarchyClassWriter`** |
| **Multi-Insn Pattern Rewriting** | Manual `AbstractInsnNode` cursor loops | Stream transforms (single-element) | **Declarative `InsnMatcher` 2.0 with named captures & `MatchBoundary`** |
| **ASM Ecosystem Interop** | Native | Separate object model | **1:1 zero-copy (`ClassVisitor`, `MethodVisitor`, `ClassNode`, `InsnList`)** |

## Installation

> [!NOTE]
> During the `0.x` evolution phase, `opkode` releases are published to a private Maven repository before public Maven Central availability. Configure your internal `maven { ... }` repository block in `settings.gradle.kts` or `build.gradle.kts` before resolving `dev.gateguardian.opkode:opkode-*`.

Align module versions with `opkode-bom` in `build.gradle.kts`:

<!-- x-release-please-start-version -->

```kotlin
dependencies {
    implementation(platform("dev.gateguardian.opkode:opkode-bom:0.1.0"))

    implementation("dev.gateguardian.opkode:opkode-core")
    implementation("dev.gateguardian.opkode:opkode-tree") // optional: ClassNode & InsnMatcher utilities

    testImplementation("dev.gateguardian.opkode:opkode-test") // optional: offline verifier & in-memory loader
}
```

<!-- x-release-please-end -->

<details>
<summary>Gradle Version Catalog (<code>gradle/libs.versions.toml</code>)</summary>

<!-- x-release-please-start-version -->

```toml
[versions]
opkode = "0.1.0"

[libraries]
opkode-bom = { module = "dev.gateguardian.opkode:opkode-bom", version.ref = "opkode" }
opkode-core = { module = "dev.gateguardian.opkode:opkode-core" }
opkode-tree = { module = "dev.gateguardian.opkode:opkode-tree" }
opkode-test = { module = "dev.gateguardian.opkode:opkode-test" }
```

<!-- x-release-please-end -->

</details>

> [!TIP]
> `opkode-core` exposes `org.ow2.asm:asm` as an `api` dependency, and `opkode-tree` exposes `opkode-core` plus `org.ow2.asm:asm-tree`. You do not need to declare matching ASM artifacts separately unless you require independent version overrides.

## Quick Start

Emit a class implementing `IntUnaryOperator`, verify its stack map frames offline, load it in memory, and invoke it:

```kotlin
import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.MethodDescriptor
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import dev.gateguardian.opkode.core.descriptor.internalName
import dev.gateguardian.opkode.core.dsl.emitClass
import dev.gateguardian.opkode.core.emit.Condition
import dev.gateguardian.opkode.core.emit.ifThenElse
import dev.gateguardian.opkode.core.emit.mul
import dev.gateguardian.opkode.core.emit.returnValue
import dev.gateguardian.opkode.test.InMemoryClassLoader
import dev.gateguardian.opkode.test.verifyBytecode
import java.util.function.IntUnaryOperator

val bytecode = emitClass(
    name = InternalName("example/ClampAndSquare"),
    interfaces = listOf(IntUnaryOperator::class.internalName),
) {
    defaultConstructor()

    method("applyAsInt", MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int)) {
        val x by param(0)

        load(x)
        ifThenElse(
            condition = Condition.LtZero,
            thenBlock = { push(0) },
            elseBlock = {
                load(x)
                load(x)
                mul<Int>()
            },
        )
        returnValue<Int>()
    }
}.verifyBytecode()

val fn = InMemoryClassLoader().defineAndInstantiate<IntUnaryOperator>(bytecode)
check(fn.applyAsInt(-3) == 0)
check(fn.applyAsInt(7) == 49)
```

## Workflows

### 1. Emit — Streaming Classes and Control Flow (`opkode-core`)

`opkode-core` provides modern classfile builders (`emitClass`, `emitInterface`, `emitAnnotation`, `emitRecord`, `emitEnum`, `emitModule`) and a streaming `CodeEmitter` DSL that automatically tracks `long`/`double` 2-slot offsets, local variable debug names, and reachability.

```kotlin
import dev.gateguardian.opkode.core.access.MethodAccess
import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.MethodDescriptor
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import dev.gateguardian.opkode.core.dsl.emitRecord
import dev.gateguardian.opkode.core.emit.add
import dev.gateguardian.opkode.core.emit.dup
import dev.gateguardian.opkode.core.emit.intSwitch
import dev.gateguardian.opkode.core.emit.mul
import dev.gateguardian.opkode.core.emit.returnValue

// Synthesizes canonical constructor, x()/y() accessors, and invokedynamic equals/hashCode/toString
val pointBytes = emitRecord(InternalName("example/Point")) {
    component<Int>("x")
    component<Int>("y")

    method("normSq", MethodDescriptor.of<Int>()) {
        loadThis(); getField(className, "x", TypeDescriptor.Int); dup<Int>(); mul<Int>()
        loadThis(); getField(className, "y", TypeDescriptor.Int); dup<Int>(); mul<Int>()
        add<Int>()
        returnValue<Int>()
    }

    method(
        name = "quadrantLabel",
        descriptor = MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.Int),
        access = MethodAccess { Public + Static },
    ) {
        val code by param(0)
        load(code)
        intSwitch {
            case(1..4) { push("quadrant"); returnValue<String>() }
            case(0) { push("origin"); returnValue<String>() }
            default { push("invalid"); returnValue<String>() }
        }
    }
}
```

| Area | Key Capabilities |
| :--- | :--- |
| **Descriptors & Versions** | `InternalName`, `TypeDescriptor`, `MethodDescriptor` (`methodDescriptor { param<Int>(); returns<String>() }`, `MethodDescriptor.of<R>()`, `void<...>()`), `TypeKind`, `ClassVersion` (with preview bit support), destructurable `FieldRef` & `MethodRef`. |
| **Isolated Access Flags** | Location-specific `ClassAccess`, `InnerClassAccess`, `FieldAccess`, `MethodAccess`, `ParameterAccess`, and `Module*Access` sets with scope DSL (`MethodAccess { Public + Static }`). |
| **Class & Member DSL** | `emitClass`, `emitInterface`, `emitAnnotation`, `emitRecord`, `emitEnum`, `emitModule`, plus zero-copy `ClassVisitor.build*` streaming adapters and `ClassWriteOptions` (`computeFrames()`, `computeMaxs()`, `manualFrames()`). |
| **Structured `CodeEmitter`** | `by param(i)` / `by local<T>()` LVT-aware delegates, scoped `withLocal`, `reified` ops (`add<T>()`, `convertPrimitive<From, To>()`, `box<T>()`, `construct<T>()`, `invokeVirtual<Owner>()`), `ifThen` / `ifThenElse`, `whileLoop` / `doWhileLoop` / `loop`, `intSwitch` (`TABLESWITCH` / `LOOKUPSWITCH`), and `tryCatch` / `tryCatchLocal`. |
| **Dynamic & Annotations** | Typed `Handles`, `BootstrapMethods`, `invokeDynamic`, `invokeLambda`, `stringConcat`, `constantDynamic`, and unified `AnnotationBuilder` (`this["k"] = v`, `"k" assign v`, `annotation<A>`, type & parameter annotations). |
| **Hierarchy Resolution** | Lazy, non-reflective `ClassHierarchyResolver` (`fromBytes`, `ofBytes`, `ofStream`, `ofClassLoader`, `cached()`, `+` composition) and `HierarchyClassWriter`. |

### 2. Match and Rewrite — Declarative Tree Transformations (`opkode-tree`)

`opkode-tree` bridges `ByteArray`, `ClassNode`, and `CodeEmitter` for safe inspection and bytecode patching. `MethodNode.rewriteAllMatches` enforces `MatchBoundary.BasicBlock` and `RangePreservation.LabelsAndFrames` by default so peephole rewrites never accidentally cross jump targets, stack frames, or `try`/`catch` boundaries.

```kotlin
import dev.gateguardian.opkode.core.emit.add
import dev.gateguardian.opkode.tree.insn.insnPattern
import dev.gateguardian.opkode.tree.insn.intConstantOrNull
import dev.gateguardian.opkode.tree.insn.rewriteAllMatches
import dev.gateguardian.opkode.tree.node.findMethod
import dev.gateguardian.opkode.tree.node.toByteArray
import dev.gateguardian.opkode.tree.node.toClassNode
import org.objectweb.asm.Opcodes

val addConstPattern = insnPattern {
    capture("rhs") { intConstant() }
    opcode(Opcodes.IADD)
}

val classNode = originalBytes.toClassNode()
val method = classNode.findMethod("compute")!!

method.rewriteAllMatches(addConstPattern) { match ->
    val delta = match["rhs"].intConstantOrNull()!!
    if (delta != 0) {
        push(delta)
        add<Int>()
    }
    // Emitting nothing when delta == 0 removes redundant `ICONST_0; IADD` while preserving labels/frames
}

val transformedBytes = classNode.toByteArray()
```

| Area | Key Capabilities |
| :--- | :--- |
| **Node I/O & Interop** | `ByteArray.toClassNode()`, `ClassNode.toByteArray()`, `Iterable<ClassNode>.toHierarchyResolver()`, `buildClassNode`, `ClassNode.addField<T>()`, and `ClassNode.addMethod()`. |
| **Safe Traversal** | Mutation-safe `forEachRealInsn` and `forEachInsnOfType<T>`, `realInsnsOfType<T>()`, and constant extractors (`intConstantOrNull`, `longConstantOrNull`, `stringConstantOrNull`, `constantValueOrNull`). |
| **Range-Aware Mutation** | `buildInsnList` with full `CodeEmitter` control flow, single-node `replace` / `insertBefore`, and `RangePreservation`-aware `replaceRange` / `removeRange` (accepting `InsnMatch` directly). |
| **`InsnMatcher` 2.0** | `insnPattern` and inline `findFirstMatch` / `findMatches`, `reified` node steps (`insn<T>`, `typeInsn<T>`, `fieldInsn<Owner, Type>`, `methodInsn<Owner>`, `ldc<T>`), named `capture(...)` slices (`match["name"]`, `captureNodes<T>()`), `MatchBoundary` (`BasicBlock`, `Label`, `Unrestricted`), `replaceAllMatches`, and `rewriteAllMatches`. |
| **Annotations & Legacy** | Reified `findAnnotation<A>()`, `addAnnotation<A>`, `ann.get<T>()`, `ann.getList<T>()`, `ann["k"] = v`, unboxed primitive array handling, and version-aware `JSR`/`RET` subroutine inlining. |

### 3. Verify and Inspect — Offline Verification and Disassembly (`opkode-test`)

`opkode-test` validates generated or transformed classes structurally and via data-flow analysis using `ClassHierarchyResolver`—even when none of the target classes exist in a `ClassLoader`—and provides isolated classloading and human-readable disassembly.

```kotlin
import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.MethodDescriptor
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import dev.gateguardian.opkode.core.dsl.ClassWriteOptions
import dev.gateguardian.opkode.core.dsl.emitClass
import dev.gateguardian.opkode.core.emit.Condition
import dev.gateguardian.opkode.core.emit.construct
import dev.gateguardian.opkode.core.emit.ifThenElse
import dev.gateguardian.opkode.core.hierarchy.ClassHierarchyResolver
import dev.gateguardian.opkode.core.hierarchy.cached
import dev.gateguardian.opkode.core.hierarchy.plus
import dev.gateguardian.opkode.test.BytecodeVerifier
import dev.gateguardian.opkode.test.InMemoryClassLoader
import dev.gateguardian.opkode.test.disassemble

// Compose an offline hierarchy from raw class bytes + standard JDK classes
val resolver = (
    ClassHierarchyResolver.fromBytes(listOf(baseBytes, subABytes, subBBytes)) +
        ClassHierarchyResolver.ofClassLoader()
).cached()

val callerBytes = emitClass(
    name = InternalName("example/Dispatcher"),
    options = ClassWriteOptions { this.resolver = resolver },
) {
    method("pick", MethodDescriptor.of(baseName.toTypeDescriptor(), TypeDescriptor.Boolean)) {
        loadParameter(0)
        ifThenElse(
            condition = Condition.IsTrue,
            thenBlock = { construct(subAName) }, // merges to `Base` without loading classes
            elseBlock = { construct(subBName) },
        )
        returnValue(baseName.toTypeDescriptor())
    }
}

// Data-flow & stack-frame verification purely against `resolver`
val verified = BytecodeVerifier.verifyBytecode(callerBytes, resolver = resolver)
val classes = InMemoryClassLoader().defineAll(baseBytes, subABytes, subBBytes, verified)
val textDump = verified.disassemble()
```

| Area | Key Capabilities |
| :--- | :--- |
| **Offline Verification** | `BytecodeVerifier` (`verifyBytecode` / `verifyClassNode` and extension shortcuts) combining `CheckClassAdapter`, `HierarchyClassWriter`, and `ClassHierarchyResolver`-backed data-flow verification. |
| **Isolated ClassLoading** | `InMemoryClassLoader` with `defineAndVerify`, `defineAs<T>()`, `defineAndInstantiate<T>()`, `loadAs<T>()`, `loader[name]`, and mutual-reference `defineAll` / `loadAll`. |
| **Disassembly & Codegen** | `disassemble()` (`Textifier`) and `toAsmifierSource()` (`ASMifier`) extensions on both `ByteArray` and `ClassNode`. |

## Modules

| Module | Coordinates | Transitive API | Purpose |
| :--- | :--- | :--- | :--- |
| `opkode-core` | `dev.gateguardian.opkode:opkode-core` | `org.ow2.asm:asm` | Value-typed descriptors & access flags, `ClassHierarchyResolver`, streaming `CodeEmitter`, structured control flow, and class/record/enum/module builders. |
| `opkode-tree` | `dev.gateguardian.opkode:opkode-tree` | `opkode-core`, `org.ow2.asm:asm-tree` | `ClassNode` I/O, mutation-safe traversal, range-preserving edits, `InsnMatcher` 2.0, `JSR`/`RET` inlining, and `AnnotationNode` extensions (`asm-commons` internal). |
| `opkode-test` | `dev.gateguardian.opkode:opkode-test` | `opkode-core`, `asm-tree`, `asm-util` | Non-reflective `BytecodeVerifier`, isolated `InMemoryClassLoader`, and `Textifier` / `ASMifier` disassembly helpers. |
| `opkode-bom` | `dev.gateguardian.opkode:opkode-bom` | *(platform constraints)* | Maven BOM / Gradle Java Platform aligning all published `opkode-*` versions. |
| `opkode-test-fixtures` | *(internal)* | — | Unpublished `JSR`/`RET`, hierarchy, and access-flag bytecode fixtures for internal test suites. |

```mermaid
flowchart TD
    bom["opkode-bom (BOM)"] -. "constraints" .-> core["opkode-core"]
    bom -. "constraints" .-> tree["opkode-tree"]
    bom -. "constraints" .-> test["opkode-test"]

    tree -->|"api"| core
    test -->|"api"| core

    core -->|"api"| asm["org.ow2.asm:asm"]
    tree -->|"api"| asmTree["org.ow2.asm:asm-tree"]
    tree -. "implementation" .-> asmCommons["org.ow2.asm:asm-commons"]
    test -->|"api"| asmUtil["org.ow2.asm:asm-util"]
    test -->|"api"| asmTree
```

## Compatibility

| Target / Component | Specification |
| :--- | :--- |
| **Published Bytecode** | Java 8 (`major version 52`, compiled with `-Xjdk-release=8`) |
| **Kotlin Compatibility** | `apiVersion` & `languageVersion` **2.2** (compiled with Kotlin 2.4.21, strict `explicitApi()`) |
| **Binary Compatibility** | Enforced via Kotlin ABI Validation (`api/*.api` public binary snapshots) |
| **OW2 ASM** | **9.11.1** |
| **CI Runtime Matrix** | Tested on Eclipse Temurin JDK **17**, **21**, and **25** |

## Development

```bash
# Enable local Git hooks (Conventional Commits + pre-push Spotless check)
./gradlew installGitHooks

# Run unit tests, Kotlin ABI validation, Spotless (ktlint), and Detekt
./gradlew check

# Run check + aggregated Dokka HTML docs + aggregated Kover XML coverage
./gradlew verifyAll

# Generate aggregated Dokka API docs (build/dokka/html) or Kover reports (build/reports/kover)
./gradlew buildDocs
./gradlew coverageReport

# Regenerate .api binary compatibility snapshots after intentional API changes
./gradlew updateKotlinAbi

# Format Kotlin sources and Gradle build scripts
./gradlew spotlessApply

# Publish opkode-core, opkode-tree, opkode-test, and opkode-bom to ~/.m2/repository
./gradlew publishToMavenLocal
```

See [RELEASING.md](RELEASING.md) for automated release, private Maven repository, Maven Central, and GitHub Pages documentation workflows.

## License

Released under the [MIT License](LICENSE). Copyright (c) 2026 Gate Guardian.
