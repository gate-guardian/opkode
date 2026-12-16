# Access-Flag Wrappers

[English](access-flags.md) | [简体中文](access-flags.zh-CN.md)

<!-- Keep this document in sync with access-flags.zh-CN.md. -->

`ClassAccess`, `InnerClassAccess`, `FieldAccess`, `MethodAccess`, `ParameterAccess`,
`ModuleAccess`, `ModulePackageAccess`, and `ModuleRequireAccess`
(in `opkode-core/src/main/kotlin/dev/gateguardian/opkode/model/`) are
`@JvmInline value class` wrappers around JVMS `ACC_*` flags. Each type models the
flags that are legal in exactly one JVMS location.

## File grouping — one file per JVMS attribute family

Flag types that belong to the same `*_info` structure and its attributes live in one
file, ordered by JVMS section number:

| File | Contents | JVMS locations |
| --- | --- | --- |
| `ClassAccess.kt` | `ClassAccess`, `InnerClassAccess` | §4.1 `ClassFile.access_flags`, §4.7.6 `InnerClasses` |
| `FieldAccess.kt` | `FieldAccess` | §4.5 `field_info` (no attribute siblings) |
| `MethodAccess.kt` | `MethodAccess`, `ParameterAccess` | §4.6 `method_info`, §4.7.24 `MethodParameters` |
| `ModuleAccess.kt` | `ModuleAccess`, `ModulePackageAccess`, `ModuleRequireAccess` | §4.7.25–27 |

Each class is followed immediately by its own
`private val *_FLAGS: List<AccessFlag>` — the flag names legal in that location, used
by `toString()` — listed in the same order as the class's `is*` accessors. This keeps
the companion object focused on the public DSL constants while the lookup table stays
next to the class it serves.

## Member order inside a class

1. **Visibility cluster** (only where the location supports visibility bits):
   `isPublic` → `isPrivate` → `isProtected` → `isPackagePrivate` → `visibility`.
2. **Remaining `is*` accessors in ascending bit-mask order** — i.e. JVMS table order.
   This keeps aliased bits (`SUPER`/`SYNCHRONIZED`/`OPEN`/`TRANSITIVE`, all `0x0020`)
   readable against the spec.
3. **Boilerplate block**, identical shape across all classes:
   `plus` → `minus` → `contains` → `hasAll` → `hasAny` → `hasNone` → `toString`.
4. **`companion object`**: `None` first → constants in ascending bit order → the
   `invoke` DSL builder.

## Deliberate exceptions

- ASM pseudo-flags that are not real JVMS access_flags (`Record`, `Deprecated`) are
  always listed last — both in `is*` accessors and in companion constants — and carry
  a KDoc explaining the pseudo-flag behavior.
- `ClassAccess` deliberately does not expose `isPrivate`/`isProtected`; its
  `visibility` reads `raw.hasAll` directly as a defensive check against malformed
  class files.
