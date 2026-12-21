package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.TypeDescriptor
import kotlin.properties.PropertyDelegateProvider
import kotlin.reflect.KProperty

/** Strongly typed immutable handle to a JVM local variable or parameter slot. */
public class Local
internal constructor(
    public val slot: Int,
    public val type: TypeDescriptor,
    public val name: String?,
    private val namedLocals: MutableMap<Int, Local>?,
) : PropertyDelegateProvider<Any?, Local> {
    public constructor(
        slot: Int,
        type: TypeDescriptor,
        name: String? = null,
    ) : this(slot, type, name, null)

    init {
        require(slot >= 0) { "Local variable slot must be >= 0, got $slot" }
        require(!type.isVoid) { "Local variable cannot have void ('V') type" }
    }

    /** Number of JVM local-variable slots occupied by this variable (`1` or `2`). */
    public val slotSize: Int
        get() = type.slotSize

    override fun equals(other: Any?): Boolean =
        this === other || (other is Local && slot == other.slot && type == other.type && name == other.name)

    override fun hashCode(): Int {
        var result = slot
        result = 31 * result + type.hashCode()
        result = 31 * result + (name?.hashCode() ?: 0)
        return result
    }

    override fun toString(): String = "Local(slot=$slot, type=${type.value}, name=$name)"

    public operator fun component1(): Int = slot

    public operator fun component2(): TypeDescriptor = type

    public operator fun component3(): String? = name

    /** Registers the property name in the owning method's local variable table, when available. */
    override fun provideDelegate(
        thisRef: Any?,
        property: KProperty<*>,
    ): Local {
        val table = namedLocals ?: return this
        val named = Local(slot, type, property.name, table)
        table[slot] = named
        return named
    }

    public operator fun getValue(
        thisRef: Any?,
        property: KProperty<*>,
    ): Local = this
}
