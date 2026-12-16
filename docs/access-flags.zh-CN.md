# 访问标志包装器（Access-Flag Wrappers)

[English](access-flags.md) | [简体中文](access-flags.zh-CN.md)

<!-- 与 access-flags.md 保持同步。 -->

`ClassAccess`、`InnerClassAccess`、`FieldAccess`、`MethodAccess`、`ParameterAccess`、
`ModuleAccess`、`ModulePackageAccess` 和 `ModuleRequireAccess`
(位于 `opkode-core/src/main/kotlin/dev/gateguardian/opkode/model/`）是围绕 JVMS
`ACC_*` 标志的 `@JvmInline value class` 包装器。每个类型只建模恰好一个 JVMS 位置下
合法的标志集。

## 文件分组 —— 每个 JVMS 属性家族一个文件

属于同一个 `*_info` 结构及其属性的标志类型放在同一文件中，按 JVMS 章节号排序：

| 文件 | 包含类型 | JVMS 位置 |
| --- | --- | --- |
| `ClassAccess.kt` | `ClassAccess`、`InnerClassAccess` | §4.1 `ClassFile.access_flags`、§4.7.6 `InnerClasses` |
| `FieldAccess.kt` | `FieldAccess` | §4.5 `field_info`（无属性同族） |
| `MethodAccess.kt` | `MethodAccess`、`ParameterAccess` | §4.6 `method_info`、§4.7.24 `MethodParameters` |
| `ModuleAccess.kt` | `ModuleAccess`、`ModulePackageAccess`、`ModuleRequireAccess` | §4.7.25–27 |

每个类后紧跟自己的 `private val *_FLAGS: List<AccessFlag>`——该位置合法的
标志名列表，供 `toString()` 使用——顺序与类内 `is*` 访问器一致。这样 companion
object 只承载公开 DSL 常量，而查找表保持在它所服务的类旁边。

## 类内成员顺序

1. **可见性簇**（仅该位置支持可见性位时）:
   `isPublic` → `isPrivate` → `isProtected` → `isPackagePrivate` → `visibility`。
2. **其余 `is*` 访问器按位掩码升序**——即 JVMS 表格顺序。这让共享同一位的别名
   (`SUPER`/`SYNCHRONIZED`/`OPEN`/`TRANSITIVE`，均为 `0x0020`）能逐行对照规范阅读。
3. **样板块**,8 个类逐字同构：
   `plus` → `minus` → `contains` → `hasAll` → `hasAny` → `hasNone` → `toString`。
4. **`companion object`**:`None` 排第一 → 常量按位序升序 → `invoke` DSL 构建器。

## 刻意例外

- 并非真正 JVMS access_flag 的 ASM 伪标志（`Record`、`Deprecated`）永远排最后——
  `is*` 访问器和 companion 常量中均如此——并带 KDoc 说明伪标志行为。
- `ClassAccess` 刻意不暴露 `isPrivate`/`isProtected`；其 `visibility` 直接用
  `raw.hasAll` 读取，作为对畸形 class 文件的防御性检查。
