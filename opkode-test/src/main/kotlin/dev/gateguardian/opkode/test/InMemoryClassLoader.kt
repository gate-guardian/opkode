package dev.gateguardian.opkode.test

import dev.gateguardian.opkode.core.descriptor.InternalName
import org.objectweb.asm.ClassReader
import java.util.concurrent.ConcurrentHashMap

/**
 * Isolated [ClassLoader] for loading generated class byte arrays directly into the host JVM
 * so native classfile verification (`VerifyError`, `ClassFormatError`, `IllegalAccessError`) is exercised.
 */
public class InMemoryClassLoader(
    parent: ClassLoader = InMemoryClassLoader::class.java.classLoader,
) : ClassLoader(parent) {
    private val definitions = ConcurrentHashMap<String, ByteArray>()

    /**
     * Registers [bytecode] under its binary class name for on-demand loading.
     */
    public fun register(bytecode: ByteArray): String {
        val binaryName = ClassReader(bytecode).className.replace('/', '.')
        registerBinary(binaryName, bytecode)
        return binaryName
    }

    /**
     * Registers [bytecode] under [name], verifying that [bytecode]'s embedded class name matches [name].
     */
    public fun register(
        name: InternalName,
        bytecode: ByteArray,
    ) {
        val actual = ClassReader(bytecode).className
        require(actual == name.value) {
            "Expected bytecode for '${name.value}', but classfile declares '$actual'."
        }
        registerBinary(name.binaryName, bytecode)
    }

    /**
     * Registers all [bytecodes] and returns their binary class names in order.
     */
    public fun registerAll(vararg bytecodes: ByteArray): List<String> = bytecodes.map(::register)

    /**
     * Registers and loads [bytecode] as a [Class].
     */
    public fun define(bytecode: ByteArray): Class<*> {
        val binaryName = register(bytecode)
        return loadClass(binaryName)
    }

    /**
     * Defines [bytecode] and forces JVM linking/bytecode verification immediately.
     */
    public fun defineAndVerify(bytecode: ByteArray): Class<*> =
        define(bytecode).also { clazz ->
            // Accessing declared members triggers JVM class linking and bytecode verification.
            clazz.declaredConstructors
            clazz.declaredMethods
        }

    /**
     * Loads a previously registered (or parent-visible) class by its [InternalName].
     */
    public fun load(name: InternalName): Class<*> = loadClass(name.binaryName)

    /**
     * Subscript alias for [load].
     */
    public operator fun get(name: InternalName): Class<*> = load(name)

    /**
     * Defines, verifies, and casts [bytecode] to subclass of [T].
     */
    public inline fun <reified T : Any> defineAs(bytecode: ByteArray): Class<out T> =
        defineAndVerify(bytecode).asSubclass(T::class.java)

    /**
     * Loads a previously registered class by [name] and casts it to subclass of [T].
     */
    public inline fun <reified T : Any> loadAs(name: InternalName): Class<out T> = load(name).asSubclass(T::class.java)

    /**
     * Defines, verifies, and instantiates [bytecode] via its no-arg constructor as [T].
     */
    public inline fun <reified T : Any> defineAndInstantiate(bytecode: ByteArray): T {
        val ctor = defineAs<T>(bytecode).getDeclaredConstructor()
        ctor.isAccessible = true
        return ctor.newInstance()
    }

    /**
     * Registers all [bytecodes] first (allowing mutual references across classes) and loads each class.
     */
    public fun loadAll(vararg bytecodes: ByteArray): Map<String, Class<*>> {
        val names = registerAll(*bytecodes)
        return names.associateWith { name -> loadClass(name) }
    }

    /**
     * Registers all [bytecodes] first (allowing mutual references) and loads each class keyed by [InternalName].
     */
    public fun defineAll(bytecodes: Iterable<ByteArray>): Map<InternalName, Class<*>> {
        val names =
            bytecodes.map { bytes ->
                val internalName = InternalName(ClassReader(bytes).className)
                registerBinary(internalName.binaryName, bytes)
                internalName
            }
        return names.associateWith { name -> loadClass(name.binaryName) }
    }

    /**
     * Registers all [bytecodes] first (allowing mutual references) and loads each class keyed by [InternalName].
     */
    public fun defineAll(vararg bytecodes: ByteArray): Map<InternalName, Class<*>> = defineAll(bytecodes.asList())

    private fun registerBinary(
        binaryName: String,
        bytecode: ByteArray,
    ) {
        val copy = bytecode.copyOf()
        val previous = definitions.putIfAbsent(binaryName, copy)
        if (previous != null) {
            check(previous.contentEquals(copy)) {
                "Conflicting duplicate bytecode definition registered for '$binaryName'."
            }
        }
    }

    override fun findClass(name: String): Class<*> {
        val bytes =
            definitions[name]
                ?: throw ClassNotFoundException("Class '$name' was not registered in InMemoryClassLoader.")
        return defineClass(name, bytes, 0, bytes.size)
    }
}
