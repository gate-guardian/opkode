# AGENTS.md

## Conventions

Access-flag wrappers (file grouping, member order, exceptions):
[docs/access-flags.md](docs/access-flags.md) — bilingual; keep
[docs/access-flags.zh-CN.md](docs/access-flags.zh-CN.md) in sync when editing.

## API conventions

Shared with `kodegen` — keep both AGENTS.md files in sync when editing.

- **Verbs**: `build*`/`*Node`/`*List` names return an artifact (`buildInsnList`,
  `buildClassNode`); `emit*` writes into a caller-provided sink (`emitClass(cv)`,
  `emit(node)`, `MethodVisitor.emit {}`). Never introduce a sink writer spelled
  `build*` or an artifact producer spelled `emit*`.
- **Parameters**: `param` is the single parameter word in both libraries. In
  opkode, `param(i)` accesses a parameter `Local`, `loadParam`/`loadAllParams`
  load values, `paramInfo`/`paramAnnotation` attach metadata, and
  `MethodDescriptor.param`/`Signatures.param` declare signature types; in kodegen,
  `param(name, type)` declares source-level parameters. Never reintroduce
  `parameter*` verb prefixes or standalone delegate-provider verbs — `Local`
  itself implements `PropertyDelegateProvider`, so `val x by param(0)` /
  `val x by newLocal<T>()` auto-register the property name in the LVT.
- **Scopes**: `*Builder`/`*Scope` lambdas stream events into the sink while they run
  (opkode); `*Spec` lambdas collect declarations for a later render pass (kodegen).
  Keep the naming honest — do not rename one family to the other.
- **Contracts**: every public entry point taking a spec/body/block lambda declares
  `contract { callsInPlace(..., EXACTLY_ONCE) }` (`AT_MOST_ONCE` when the visitor may
  skip emission) and invokes the lambda lexically in its own body. Same-module relay
  functions may declare contracts to propagate verification; cross-module plumbing
  must be no-lambda internal helpers.
- **Validation**: only `require` what is *always* wrong — JVMS/JLS-illegal output,
  malformed names, duplicate/conflicting declarations, features below the configured
  version. Semantic checks needing classpath knowledge belong to
  `opkode-util`'s `BytecodeVerifier`, not the DSL.
- **Error messages**: `"<subject> must|requires|cannot <constraint>[, got <actual>]"`
  — no trailing period.
- **Version gating**: `version: ClassVersion` both writes the classfile major and
  gates features (opkode); `release`/`kotlinVersion` only gate (kodegen; `0`/`null`
  = ungated). Gate features at their introduction version via
  `requireVersion`/`requireRelease`.
- **No sink overloads for artifact producers**: `*File`/`build*` entries return their
  artifact; callers write it out themselves. Do not add `emit*File(Appendable)`
  overloads.
- **Type declaration verbs**: bare source keywords/compounds wherever host syntax
  permits — kodegen `enum`/`record`/`dataClass`/`companionObject` (java/kotlin) and
  `struct`/`union`/`trait`/`impl`/`mod`/`namespace`/`typedef` (c/cpp/rust/zig); the
  `Decl` suffix exists only where the word itself is a Kotlin hard keyword
  (`classDecl`/`interfaceDecl`/`objectDecl`). opkode declares through `emit*`/`build*`
  verb families instead.
- **Annotations**: `annotation` is the single annotation word in both libraries;
  positional context disambiguates it. Declaring annotation types: opkode
  `emitAnnotation`/`buildAnnotation` (single-word like every `emit*`/`build*` type
  entry — instance application is never a top-level operation, so there is no
  ambiguity), kodegen-java `interfaceDecl { annotation() }`, kodegen-kotlin the
  `annotation()` modifier. Applying instances: builder-scope `annotation(type) {}` /
  reified `annotation<A>()`, plus opkode's `paramAnnotation`/`typeAnnotation`/
  `insnAnnotation`/`localVariableAnnotation`/`tryCatchAnnotation` variants. Never
  reintroduce `annotate` as a public use-site verb (it exists only as internal
  pipeline plumbing in opkode) or per-type value overloads. opkode values take the
  closed `element_value` universe as `Any` (primitives, `String`,
  `TypeDescriptor`/`InternalName`, enum constants, one-dimensional arrays)
  validated at emission; nested annotations and explicit arrays stay structured
  (`annotation`/`array` blocks). kodegen args stay raw source text.
- **Method headers (opkode)**: `annotation`/`paramAnnotation`/`typeAnnotation`/
  `paramInfo`/`attribute` are buffered in `MethodBuilder` and flushed at method
  close — there is deliberately no declare-before-code ordering constraint; do not
  add one back.
- **Expression text (kodegen)**: initializer parameters on declaration verbs
  (`field`/`valProp`/`varProp`) are `CodeSnippet`-typed — `CodeSnippet.raw` for
  literals (no `%` parsing), `CodeSnippet.of` for templates. Do not add raw `String`
  expression parameters.
- **Control flow**: `block` is deliberately overloaded across the two libraries —
  opkode `block { exit -> }` is an escapable bytecode region, kodegen `block {}`
  emits a literal `{ ... }` source block; do not "unify" them. Structure names are
  domain-honest: opkode uses `ifThen`/`ifThenElse`, `loop`/`whileLoop`/`doWhileLoop`
  (`LoopScope` break/continue), `intSwitch`/`tableSwitch`/`lookupSwitch`, and
  `tryCatch { tryBlock; catch; catchAll; finally }` — `finally` is emitted
  javac-style (inlined per completion path + a synthetic catch-all guard, plus
  interception that injects it before `xRETURN` and backward `GOTO` escapes;
  forward/conditional escapes are rejected, and its body must be
  stack-balanced). kodegen uses chained `*Block` verbs —
  `ifBlock {}.elseIf {}.elseBlock {}`, `tryBlock {}.catch {}.finallyBlock {}`.
  Labels/frames (`label`, `markLabel`, `jumpIf*`, `frame`) are bytecode-only.
  `Comparison` is the single comparison vocabulary in opkode: unary `jumpIf` and the
  structured forms test one operand against zero/null or compare references by
  identity, while `jumpIfCompare(comparison, type)` and the `(comparison, type, ...)`
  overloads of `ifThen`/`ifThenElse`/`whileLoop`/`doWhileLoop`/`breakIf`/`continueIf`
  compare two numeric operands of any primitive type — never split the enum per
  operand shape again.

- **Escape hatches**: grade by hidden-state blast radius — additive-only holes
  (`attribute`, `lineNumber`) are not really escapes and need no marker; raw
  content must still flow through the managed pathway (the exposed `mv` is the
  tracker-wrapped visitor on purpose — never expose the unwrapped one); the
  `raw` marker is reserved for bypassing an existing structured alternative
  (kodegen `CodeSnippet.raw` vs `of`, opkode `localVariable` vs `Local`
  bookkeeping) so that `grep raw` stays a viable audit — do not mark low-level
  vocabulary that has no structured counterpart (`frame`, `iinc`). Instruction
  vocabulary is principled, not exhaustive: category is expressed by type, not
  by mnemonic — `returnValue(type)` covers the reference form, so bare
  `returnRef` was removed; genuinely type-agnostic stack vocabulary
  (`pop`/`pop2`/`dup`/`dupX1`/`dupX2`/`swap`) stays. When enforcement is unavailable (custom
  emitters bypassing the tracker), hatches degrade gracefully rather than fail.

## Verification

`./gradlew :<module>:check` runs compile, tests, ktlint (Spotless), detekt, explicit-API
checks, and Kotlin ABI validation (`<module>/api/<module>.api` dump).
  emitters bypassing the tracker), hatches degrade gracefully rather than fail.
