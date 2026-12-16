# opkode API 重构计划

**评审稿 · 2026-12-15**　以下 Kotlin 示例描述目标接口。当前仓库尚未实施这些改动。

目标是让生成新类、改写已有方法和编译器批量生成字节码各有一条清晰的调用路径。先用三个可执行示例固定行为，再按依赖顺序改造 API。功能删除单独评审，便于保留仍有下游需求的部分。

## 1. 已确定的边界

- 允许破坏源码和二进制兼容性。统一使用 `InternalName`、`TypeDesc`、`MethodDesc`、`JvmSignature`，不保留旧名称的 `typealias`。
- 保留 JVM 操作数栈、显式类型转换、结构化控制流，以及对 ASM `ClassVisitor`、`MethodVisitor`、`ClassNode` 和 `InsnList` 的直接访问。
- 编译器可以只用类名和描述符工作。`reified` 用于调用方已知 Kotlin 类型的场景，不要求目标类能被加载。
- 批量构建支持预注册类声明、交叉引用和共享层级解析。AST、IR、构建调度和文件输出由调用方管理。
- 沿用现有 Java 8 字节码目标和 Kotlin 2.2 语言级别。继续以 `value class` 表达名称和描述符。

## 2. 三条目标调用路径

### 生成新类

现有调用需要创建 `ClassWriter`、选择计算标志、调用 `writer.emitClass`，最后取出字节数组。目标入口直接返回 `ByteArray`。

```kotlin
val bytes = buildClass(InternalName("example/Math")) {
    defaultConstructor()
    method("square", MethodDesc.of(TypeDesc.Int, TypeDesc.Int)) {
        val x by param(0)
        load(x)
        dup<Int>()
        mul<Int>()
        returnValue()
    }
}
```

`buildClass` 默认自动计算栈帧和最大栈深度，允许传入 `hierarchy`。已有 ASM 管线继续使用 `visitor.emitClass`，由调用方控制写出方式。`MethodBuilder.returnValue()` 根据声明的返回类型选择指令，独立 `CodeEmitter` 仍接受显式类型。操作数栈是否匹配由验证器检查。

**验收**　按第 3 节选定的模块方案，只声明一个生成依赖即可编译示例。生成类通过验证，调用 `square(7)` 得到 `49`。另测 `void`、引用、`long`、`double` 返回和宽参数槽位。

### 改写已有方法

现有调用要在 `toClassNode()`、查找方法、改写和 `toByteArray()` 之间传递节点。以下示例用 `inputBytes` 表示含有 `compute(int)` 方法的原始类。

```kotlin
val modified = inputBytes.transform {
    method("compute", MethodDesc.of(TypeDesc.Int, TypeDesc.Int)) {
        removeMatches {
            intConstant(0)
            opcode(Opcodes.IADD)
        }
    }
}
```

建议 `ByteArray.transform` 接受 `ClassNode.() -> Unit`，返回写出的 `ByteArray`。块内的 `method` 精确匹配名称和描述符，找不到时报告类名和完整方法签名。可选查找沿用 `findMethod`。`removeMatches` 返回删除次数，沿用 `MethodNode` 的 `BasicBlock` 匹配和 `LabelsAndFrames` 保留策略。

**验收**　同名重载中只修改指定方法。删除 `x + 0`，保留 `x + 1`，无匹配时计数为零。跳转目标、栈帧和异常处理边界两侧的指令不能合并匹配。检查改写后的指令和实际运行结果。

### 编译器批量生成字节码

现有调用方要自行组合 `ClassHierarchyResolver`、缓存和多个 `HierarchyClassWriter`。目标接口直接使用编译器已有的 `ClassInfo`。示例中的 `hierarchy` 提供外部依赖和目标 JDK 的类信息。

```kotlin
val base = ClassInfo(InternalName("example/Base"))
val derived = ClassInfo(InternalName("example/Derived"), superName = base.name)

val classes = buildClasses(hierarchy) {
    declare(base)
    declare(derived)

    buildClass(derived) { defaultConstructor() }
    buildClass(base) { defaultConstructor() }
}
```

建议返回 `Map<InternalName, ByteArray>`。先登记全部类头，首次生成时固定声明集合。批内声明优先于外部依赖，缓存限定在本批次。重复声明、未声明就生成、类头不一致和重复输出都报告具体类名。外部依赖由调用方提供并管理生命周期。

**验收**　除上面的逆序生成外，另测两个尚未生成的子类在分支汇合时需要推导共同父类，以及两个类互相引用。交换生成顺序后，所有类仍可验证并执行。缺失父类时给出解析链，下一批补齐依赖后能成功。

## 3. API 取舍

| 范围 | 计划 | 理由 |
| --- | --- | --- |
| 类型模型 | `TypeDescriptor` → `TypeDesc`，`MethodDescriptor` → `MethodDesc`，同步调整 `methodDesc {}`、`toTypeDesc()`、`toMethodDesc()` | 保留名称、描述符、泛型签名之间的区别 |
| 方法声明 | 固定签名用 `MethodDesc.of`，动态参数列表保留集合入口和 `methodDesc {}` | 覆盖手写 DSL 和编译器生成，避免再增加一组按参数个数区分的 `method<T>` |
| 方法体 | 增加按声明返回的 `returnValue()`（`MethodBuilder` 成员已落地，2026-12-16），保留独立指令片段的显式返回类型 | 减少重复类型信息 |
| 类型层级 | 保留 `ClassInfo`、可插拔解析器、严格查询和非反射写出。统一从解析器到 `toHierarchy()` 的推荐路径 | 生成、改写、验证共用同一份依赖信息 |
| 指令变换 | 增加 `transform` 和 `removeMatches`，保留带捕获的改写与直接节点操作 | 区分删除、替换和跳过。`replaceAllMatches` 的回调返回 `null` 表示跳过，空指令列表表示删除 |
| 验证与调试 | 以 `verify()`、`diagnose()`、`disassemble()` 为主要入口 | 区分返回验证后字节码、收集多条诊断和文本查看 |

保留结构化控制流、局部变量、访问标志、注解、泛型签名、Record、Enum、`invokedynamic` 和 `ConstantDynamic`。维护 `Unit` 与 JVM `void` 的区别。`InternalName` 仍支持数组操作数，声明类时继续拒绝数组名。

### 模块选择

| 方案 | 单类与批量生成依赖 | 影响 |
| --- | --- | --- |
| ~~合并 `commons`（建议）~~ **已执行（2026-12-15）** | `opkode-core` | 类路径和层级解析已移入 `core`，模块减为 `core`、`tree`、`util` 三个功能模块和 BOM |
| 保留独立的 `commons`（未采纳） | `opkode-commons`，传递引入 `core` | 将依赖层级解析的字节数组入口放在 `commons`。只用流式 Visitor 的项目仍可单独依赖 `core` |

两种方案都保留目录、JAR、JDK 和 `ct.sym` 支持。阶段 0 记录基线，阶段 2 对照 JAR 大小和依赖树，评估合并成本。生成、改写和验证的行为要求相同。

### 待评审的减法

删除提案已展开为第 6 节的逐项清单。原则不变：按三个目标场景评估，仓库内的调用情况无法代表外部项目的使用情况；每项给出影响与替代路径，逐项裁定。

## 4. 实施顺序

各阶段可独立评审。先完成可用的生成和改写路径，再集中移除候选功能。每次公开 API 变化都审阅对应的 `.api` 差异。

| 阶段 | 工作内容 | 完成条件 |
| --- | --- | --- |
| 0. 行为基线 | 运行现有 `check`，用当前接口补齐上面三个场景。记录公开入口、依赖树、JAR 大小及已有失败 | 有可重复的输入、预期输出和对照数据 |
| 1. 类型命名 | 全模块迁移类型、DSL、扩展函数、测试、KDoc 和示例。保持描述符解析和发射行为 | 原语、可空装箱、数组、`Unit`、`void` 和 ASM 往返测试通过，公开 API 无旧别名 |
| 2. 模块与层级（已合并 commons→core，2026-12-15） | ~~确定生成入口所在模块。若合并，迁移类路径、层级实现及测试，合并重复的 `requireClassName`，同步 Gradle settings、模块依赖、BOM、Dokka、Kover 和发布任务~~ | `core` 的 ASM 依赖只有 `asm`（已满足）。`tree`、`util` 的生产代码互不依赖，项目和发布元数据一致 |
| 3. 单类生成（已执行） | ~~复用 `HierarchyClassWriter.write` 的当前类注册逻辑与 `ClassVisitor.emitClass`。实现按声明返回，清理测试专用的重复生成逻辑~~ | `buildClass`/`buildInterface`/`buildEnum`/`buildRecord`/`buildAnnotationInterface`/`buildModule` → `ByteArray`（`Build.kt`，`COMPUTE_FRAMES`+自注册免费）；`TestEmitSupport` 的 `ComputeFrames` 分支委托公开 `build*` |
| 4. 批量生成（已执行） | ~~基于阶段 3 复用单类写出，增加声明集合、批次缓存和冲突诊断~~ | `buildClasses(hierarchy) { declare(ClassInfo); buildClass(name){…} }` → `LinkedHashMap`。类头由 `declare` 供给（"类头不一致"构造上不可能）；批内声明优先于外部依赖；`buildInterface`/`buildEnum`/`buildRecord`/`buildAnnotationInterface` 同款；`module-info` 不进批 |
| 5. Tree 改写 | 在 `ClassNodeIo`、`TreeNodes` 和 `InsnMatcher` 上补充目标入口。允许传入与生成阶段相同的 `hierarchy` | 重载选择、删除计数、控制流边界、标签保留和改写后的运行测试通过 |
| 6. 删减与迁移 | 按评审结果删除或内收功能，先迁移内部调用方。清理无用依赖，更新 README、RELEASING 和迁移指南 | 三个示例可从公开 API 编译运行。每个删除项都有影响说明和迁移办法 |

## 5. 最终验收

- [ ] 审阅 `./gradlew updateKotlinAbi` 产生的差异，按模块列出新增、重命名和删除的公开入口，区分模块迁移与真实删除。
- [ ] 在 JDK 25 运行 `./gradlew verifyAll`，并按现有 CI 矩阵在 JDK 17、21 运行 `./gradlew test`。
- [ ] 在隔离的本地 Maven 仓库执行 `publishToMavenLocal`。用独立消费项目通过 BOM 验证所有保留模块的依赖与示例。
- [ ] 对照阶段 0 的结果，说明调用步骤、公开 API 数量、依赖和产物体积的变化。确认用户无需加载目标类即可完成生成、变换和验证。

**评审建议**　先看三个调用示例能否覆盖日常工作，再看 `commons` 合并的体积代价与删除清单。

## 6. 删除清单（逐项评审）

本节把第 3 节的删除提案展开为可逐项裁定的清单。"位置"指当前 main sourceSet；"迁移"是删除后用户的替代路径。附注列连锁影响，建议列给出倾向性意见。

### ~~6.1 Module DSL（`opkode-core`）~~ — 保留（2026-12-15）

**裁定（2026-12-15）：保留，不删。** 理由：`emitModule` 与 `emitEnum`/`emitRecord`/`emitAnnotationInterface` 同属"生成各类 classfile"能力面，删除留下语义破洞；`ModuleRequireAccess`/`ModulePackageAccess` 的标志位隔离正是本库核心卖点（与 `ACC_VOLATILE`/`ACC_BRIDGE` 防撞同一逻辑）；编译器后端存在真实的 `module-info` 产出需求；且其自包含（一个文件加三个标志类型、零额外依赖），可逆成本接近零。`module-info` 虽是无方法体的纯头类文件，DSL 的重量级部分用不上，但维护负担同样轻。

原候选条目备查：`ClassVisitor.emitModule`（`Emit.kt`）、`ModuleBuilder`（`ModuleBuilder.kt`）、`ModuleAccess`/`ModuleRequireAccess`/`ModulePackageAccess`（`model/ModuleAccess.kt`）。内部调用方为 `TestEmitSupport.kt` 的 `emitModule` 包装；`ClassNode`/树路径读写 `module-info` 不受影响。

### ~~6.2 常量池扫描（`opkode-commons`）~~ — 已删除（2026-12-15）

**裁定：已删除并落地。** 迁移路径为 `jdeps`、`ClassReader` + 自写访问器、或拷贝已删实现（`git` 历史中可取回）。

已执行的移除：~~`classpath/ConstantPoolScanner.kt` 整文件（`ConstantPoolScanner.scan(ByteArray)`/`scan(ClassReader)`、`ClassDependencies`、`ClassFileSource.scanDependencies`、`ClassPath.scanAllDependencies`）~~、`ConstantPoolScannerSpec.kt`、`opkode-commons.api` 三个类块（`ClassDependencies`/`ConstantPoolScanner`/`ConstantPoolScanners`）、README 四处表述。`classpath` 包现只剩 `ClassPath`/`ClassFileSource` 读取与 Zip/Jrt/ct.sym 实现。

### ~~6.3 JSR/RET 内联（`opkode-tree`）~~ — 已删除（2026-12-15）

**裁定：已删除并落地。** 迁移路径为 ASM `asm-commons` `JSRInlinerAdapter` 直接使用。

已执行的移除：~~`tree/JsrInlining.kt` 整文件（`hasJsrOrRet`、`inlineJsrIfNeeded` ×2）~~、`opkode-tree` 的 `compileOnly`/`testImplementation(asm-commons)` 及 catalog 条目、`opkode-tree.api` 对应条目、README 三处表述及依赖图边。`TreeScaffoldSpec` 整体删除（其唯一目的是 asm-commons 集成），`JsrAndPredicatesSpec` 中与 JSR 相关的用例删除、余下 `isCompileTimeConstant` 用例更名保留为 `NodePredicatesSpec`。`JsrFixtures` 及 `FixturesSpec` 自测保留，供解析/遍历/验证旧字节码的测试继续使用。连锁项：`< V1_6` 输入经 `transform` 写出 `StackMapTable` 的策略须写入文档（见第 7 节）。

### ~~6.4 ASMifier 包装 + Disassembler（`opkode-util`）~~ — 已删除（2026-12-15）

**裁定：已删除并落地。** 迁移路径为 ASM `TraceClassVisitor` + `ASMifier`/`Textifier` 直接调用。

已执行的移除：~~`ByteArray.toAsmifierSource(...)`、`ClassNode.toAsmifierSource()`、`ByteArray.disassemble(...)`、`ClassNode.disassemble()`~~——`util/Disassembler.kt` 整文件及 `DisassemblerSpec`、`opkode-util.api` 对应条目（`Disassemblers`）、README 表述（§3 标题改为 "Verify — Offline Verification"、特性行、模块表、示例 import）。`asm-util` 依赖保留（`BytecodeVerifier` 内部仍用 `CheckClassAdapter`/`Textifier`）。

### ~~6.5 反射式 `ofClassLoading`（`opkode-core`）~~ — 已删除（2026-12-15）

**裁定：已删除并落地。** 迁移路径为调用方提供 `ClassInfo` 或自写 resolver；迁移指南需附 `Class.forName` 版实现片段（`ClassHierarchySpec` 中已有同款示例）。

已执行的移除：~~`ClassHierarchyResolver.ofClassLoading(loader)`、`ofClassLoading(lookup)` 两个工厂及私有 `loadClassForHierarchy`、`findClassViaLookup`、`lookupFindClassMethod`、`MethodHandles`/`Method`/`InvocationTargetException` 导入（`ClassHierarchyResolver.kt`）~~，`opkode-commons.api` 对应条目，README 表述。关联决定按原计划执行：`ClassInfo.of(Class<*>)`、`ClassInfo.of<T>()` 保留；`ClassHierarchySpec` 动态类测试已改为 `InMemoryClassLoader` + 自写 fun-interface resolver 演示迁移写法。

### ~~6.6 `InMemoryClassLoader` 迁至测试设施~~ — 已迁出（2026-12-15）

整个类（`register`、`registerAll`、`define`、`defineAndVerify`、`load`、`get`、`defineAs`、`loadAs`、`defineAndInstantiate`、`loadAll` 等 12 个入口）从 ~~`dev.gateguardian.opkode.util`~~ 移至 `dev.gateguardian.opkode.testfixtures`。

附注：性质为搬迁而非删除，`.api` 差异按此标注；落地条件见第 7 节对应小节（补 core 依赖、迁移指南替代片段、工件发布决策推迟）。

已执行的迁移：

- `InMemoryClassLoader.kt` 包名改 `dev.gateguardian.opkode.testfixtures`；`InMemoryClassLoaderSpec.kt` 同迁（去掉 `BytecodeVerifier` 预校验避免对 util 的测试依赖）。
- 同日后续：`opkode-test-fixtures` 模块整体并入 `opkode-core` 的 `java-test-fixtures`（`src/testFixtures`），fixtures 四文件（`HierarchyFixtures`/`AccessFlagFixtures`/`JsrFixtures`/`InMemoryClassLoader`）随包迁入，自测进 core `src/test`；消除了 `core:test → fixtures:main → core:main` 的项目环，消费方改 `testImplementation(testFixtures(projects.opkodeCore))`，settings 模块减一。
- 全部测试 import 更新（core×8、commons×1、util×2、tree×3 等文件，含同包补导入）；`opkode-util.api` 移除该类条目。
- README：Quick Start 与 Verify 示例改用手写 `ClassLoader`/`defineClass` 片段（用户可见的替代路径），删除 "Isolated ClassLoading" 特性行，模块表两行同步。

### 6.7 别名、糖与重载精简（跨模块）

`cached(cache: HierarchyCache)` 重载与 `HierarchyCache` 接口按第 7 节结论**保留**，不在裁剪范围。其余候选逐项裁定：

| 候选 | 现状 | 建议 |
| --- | --- | --- |
| ~~`CodeEmitter.returnConstant` 9 个重载（Boolean…String）~~ — 已删除（2026-12-16） | `push` + 具体 `xRETURN` 的复合糖 | 已按建议执行：`push(x)` + `MethodBuilder.returnValue()`（按声明返回）覆盖全部场景；`MethodBuilder.returnValue()` 成员同步落地 |
| `returnNull()`、`returnDefault(type)`/`returnDefault<T>()` | 复合糖 | 保留：`null`/默认值常用，删除无损但无收益——可评审 |
| `MethodDescriptor.of(returnType, p0..p3)` 4 个定长重载 | 与 `of(returnType, Iterable)` 并存 | 先测 `vararg` 数组分配与装箱差异，无差异则收敛为 `of(returnType, vararg params)` |
| `MethodDescriptor.void(params)` | `of(Void, params)` 别名 | 删 |
| `MethodDescriptorBuilder.returnsVoid()` | `returns(Void)` 别名 | 删 |
| `ClassHierarchyResolver.get`、`ClassHierarchy.get`、`InsnMatch.get(name)` 下标别名 | 操作符糖 | 保留：惯例糖，维护成本低 |
| `ClassHierarchyResolver.of` 的 Iterable/vararg/Map 三态、`ofBytes` 四态 | 构造族重复 | vararg 转发 Iterable 即可，或删 vararg；逐项看 ABI 再定 |
| `ClassFileSource.toHierarchyResolver()` 对 `ClassHierarchyResolver.ofSource` | 双入口 | 按第 3 节"统一推荐路径"只留一个 |
| `toClassHierarchy`/`toClassHierarchyResolver`（Iterable+Map 共 4 个） | tree 桥接族 | 每族保留一个接收者形态 |
| `BytecodeVerifier.verify`/`diagnose` 对象方法对 `ByteArray`/`ClassNode` 扩展 | 双入口 | 以扩展为主入口（第 3 节已定），对象方法收 internal 或删 |
| `findConstructors`/`findClinit` | `findMethods("<init>")`/`findMethod("<clinit>", VoidNoArgs)` 一行糖 | 删；`findMethod`/`findField`/`findMethods` 保留 |
| `InsnTraversal` 糖族：`realInsnsOfType`、`forEachInsnOfType`、`firstInsnOfTypeOrNull`、`anyRealInsn`、`realInsnCount` | 遍历糖 | 逐项判断；`forEachRealInsn`（mutation-safe 预取）保留 |

## 7. 评审补充（2026-12-15）

按影响面排序。第 1、2 条在阶段 1 之前定稿，第 5 条在阶段 6 之前定稿。

### 命名与 `java.lang.constant` 对齐

JDK 中 `MethodDesc` 表示 owner+name+`MethodTypeDesc` 的方法引用，对应本库 `MethodRef`；`(...)R` 方法类型描述符叫 `MethodTypeDesc`。`MethodDescriptor` → `MethodDesc` 会与目标用户熟悉的语义冲突，建议改为 `MethodTypeDesc`。`TypeDescriptor` → `TypeDesc` 可接受；若要进一步对齐，JDK `ClassDesc` 覆盖 `L…;`、原始类型与数组全部字段类型。

### `transform` 内 `method` 与 `ClassBuilder.method` 同名不同义

`ClassNode` 作用域内 `method(name, desc) {}` 是严格查找并编辑，`ClassBuilder.method`（含 `EnumBuilder`、`RecordBuilder`）是声明新方法，且两者块接收者不同（`MethodNode` vs `MethodBuilder`）。建议改名 `modifyMethod`，与 `addMethod`（新增）、`findMethod`（可空查找）形成三分命名。补充约定：无描述符遇重载时报歧义错误；找不到时抛固定异常类型，附类名与完整签名。

### `transform` 其余约定

- `hierarchy` 参数默认 `ClassHierarchy.Default`；写出优先使用 `HierarchyClassWriter(ClassReader, hierarchy)` 构造器复用常量池。
- 明确是否暴露 `parsingOptions` / writer flags；输出不默认 `verify()`，与生成路径保持正交。
- 删除 JSR/RET 内联后，对 `< V1_6` 输入类 `transform` 会写入 `StackMapTable`：选择升级版本或报错，写入迁移文档。

### `buildClasses` 语义显式化

- `declare` 必须在首次 `buildClass` 之前完成，之后调用抛错并写入 KDoc（或改两段式 `declarations {}` + `build {}`）。
- 返回值用 `LinkedHashMap` 并承诺迭代顺序（构建顺序）。
- 文档明确批次作用域为单线程；共享解析缓存须为线程安全实现。
- `declare` 而未 `buildClass` 合法（供批内解析）。**已裁定（执行时）**：`buildClass(name)` 经默认 `block = {}` 覆盖无体重载；批量作用域提供 `buildInterface`/`buildEnum`/`buildRecord`/`buildAnnotationInterface`，`module-info` 不进批（无 `InternalName` 键、无父类解析需求）。
- 重复声明、未声明生成、类头不一致、重复输出的诊断固定异常类型。

### `InMemoryClassLoader` 迁入测试设施的落地条件（已执行）

- 各模块测试已同时依赖 util 与 fixtures，迁移为纯文件搬运，`InMemoryClassLoaderSpec` 同迁。
- `.api` 差异评审标注为搬迁而非删除。
- 迁移指南附 `defineClass`/`URLClassLoader` 替代片段。
- 已采用 `java-test-fixtures` 并入 `opkode-core`（fixtures 依赖面恰为 core + asm + asm-tree）：testFixtures 变体不进 `abiValidation` 的 main ABI、默认不发布；以后若需对外提供 `InMemoryClassLoader`，发布 `opkode-core-test-fixtures` 变体即可。

### `cached(cache: HierarchyCache)` 保留

`UnboundedHierarchyCache`、`LruHierarchyCache` 已实现私有，公开面为 `fun interface HierarchyCache` 与 `cached(cache)` 重载。"收为内部细节"不删除该重载——编译器批量场景需要按批控制缓存生命周期与驱逐策略。

### 模块合并补充论据（合并已执行，2026-12-15）

- `JrtClassPath`、`CtSymClassPath` 全部走 `java.nio` API 加运行时守卫（`ProviderNotFoundException` → `UnsupportedOperationException`），合入 core 不破坏 Java 8 字节码目标。
- 删除 JSR 内联后 `tree` 的 `compileOnly(asm-commons)` 依赖整体消失，全库 ASM 依赖收敛为 `asm`、`asm-tree`、`asm-util`。
- 阶段 0 增加记录各模块 class 数与 JAR 体积，阶段 2 据此定量评估合并成本。

### 杂项

- `removeMatches` 更名 `removeAllMatches`，对齐 `replaceAllMatches`/`rewriteAllMatches`。
- `MethodDesc.of(returnType, p0…)` 返回值在前的参数序与 `(I)I` 文本序相反，利用改名窗口评估 `of(returnType, vararg params)` 收敛或强化 KDoc 与示例。
- `replaceAllMatches` 的"`null` 跳过、空 `InsnList` 删除"约定写入 KDoc。
