@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode.hierarchy

import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.TypeDescriptor
import java.util.ArrayDeque

@JvmSynthetic
internal fun isSubtypeOfInternal(
    hierarchy: ClassHierarchy,
    subType: InternalName,
    superType: InternalName,
): Boolean {
    val fastResult = checkTrivialSubType(subType, superType)
    return when {
        fastResult != null -> fastResult
        subType.isArray && superType.isArray -> isArraySubTypeOf(hierarchy, subType, superType)
        superType.isArray -> false
        subType.isArray -> superType == InternalName.Cloneable || superType == InternalName.Serializable
        else -> walkSuperHierarchy(hierarchy, subType, superType)
    }
}

@JvmSynthetic
internal fun commonSuperClassInternal(
    hierarchy: ClassHierarchy,
    type1: InternalName,
    type2: InternalName,
): InternalName =
    when {
        type1 == type2 -> type1
        type1 == InternalName.Object || type2 == InternalName.Object -> InternalName.Object
        type1.isArray && type2.isArray -> commonArraySuperClass(hierarchy, type1, type2)
        isSubtypeOfInternal(hierarchy, type2, type1) -> type1
        isSubtypeOfInternal(hierarchy, type1, type2) -> type2
        type1.isArray || type2.isArray -> InternalName.Object
        else -> findCommonClassAncestor(hierarchy, type1, type2)
    }

@JvmSynthetic
internal fun superclassChainInternal(
    hierarchy: ClassHierarchy,
    name: InternalName,
): List<InternalName> {
    val initial =
        if (name == InternalName.Object || name.isArray) {
            null
        } else {
            hierarchy.resolveOrNullForQuery(name, listOf(name))
        }
    if (initial == null || initial.isInterface) {
        return emptyList()
    }
    val chain = ArrayList<InternalName>()
    val trail = ArrayList<InternalName>()
    val visited = HashSet<InternalName>()
    visited.add(name)
    trail.add(name)
    var current = initial.superName
    while (current != null && visited.add(current)) {
        chain.add(current)
        trail.add(current)
        current =
            if (current == InternalName.Object) {
                null
            } else {
                hierarchy.resolveOrNullForQuery(current, trail)?.superName
            }
    }
    return chain
}

@JvmSynthetic
internal fun allInterfacesInternal(
    hierarchy: ClassHierarchy,
    name: InternalName,
): Set<InternalName> {
    if (name.isArray) {
        return setOf(InternalName.Cloneable, InternalName.Serializable)
    }
    val result = LinkedHashSet<InternalName>()
    val visitedClasses = HashSet<InternalName>()
    val parentOf = HashMap<InternalName, InternalName?>()
    val queue = ArrayDeque<InternalName>()
    queue.add(name)
    visitedClasses.add(name)
    parentOf[name] = null
    while (queue.isNotEmpty()) {
        val current = queue.removeFirst()
        val info = hierarchy.resolveOrNullForQuery(current, buildChain(current, parentOf)) ?: continue
        val superName = info.superName
        if (superName != null && superName != InternalName.Object && visitedClasses.add(superName)) {
            parentOf[superName] = current
            queue.add(superName)
        }
        for (iface in info.interfaces) {
            result.add(iface)
            if (visitedClasses.add(iface)) {
                parentOf[iface] = current
                queue.add(iface)
            }
        }
    }
    return result
}

@JvmSynthetic
internal fun superTypesInternal(
    hierarchy: ClassHierarchy,
    name: InternalName,
): Set<InternalName> {
    val result = LinkedHashSet<InternalName>()
    result.addAll(superclassChainInternal(hierarchy, name))
    result.addAll(allInterfacesInternal(hierarchy, name))
    return result
}

private fun checkTrivialSubType(
    subType: InternalName,
    superType: InternalName,
): Boolean? =
    when {
        superType == subType || superType == InternalName.Object -> true
        subType == InternalName.Object -> false
        else -> null
    }

private fun isArraySubTypeOf(
    hierarchy: ClassHierarchy,
    subType: InternalName,
    superType: InternalName,
): Boolean {
    val subComp = TypeDescriptor(subType.value).componentType()
    val superComp = TypeDescriptor(superType.value).componentType()
    return if (subComp.isReference && superComp.isReference) {
        isSubtypeOfInternal(hierarchy, subComp.toInternalName(), superComp.toInternalName())
    } else {
        subComp == superComp
    }
}

private fun walkSuperHierarchy(
    hierarchy: ClassHierarchy,
    subType: InternalName,
    superType: InternalName,
): Boolean {
    val superInfo = hierarchy.resolve(superType)
    if (superInfo != null && !superInfo.isInterface) {
        return walkSuperClassChain(hierarchy, subType, superType)
    }
    val visited = HashSet<InternalName>()
    val parentOf = HashMap<InternalName, InternalName?>()
    val queue = ArrayDeque<InternalName>()
    queue.add(subType)
    visited.add(subType)
    parentOf[subType] = null
    var matched = false
    while (!matched && queue.isNotEmpty()) {
        val current = queue.removeFirst()
        val info = hierarchy.resolveOrNullForQuery(current, buildChain(current, parentOf))
        if (info != null) {
            matched = enqueueSupertypes(info, current, superType, visited, parentOf, queue)
        }
    }
    return matched
}

private fun walkSuperClassChain(
    hierarchy: ClassHierarchy,
    subType: InternalName,
    superType: InternalName,
): Boolean {
    val visited = HashSet<InternalName>()
    val trail = ArrayList<InternalName>()
    var current: InternalName? = subType
    var matched = false
    while (!matched && shouldVisitSuper(current, visited)) {
        val target = current!!
        trail.add(target)
        val superName = hierarchy.resolveOrNullForQuery(target, trail)?.superName
        matched = superName == superType
        current = if (!matched && superName != InternalName.Object) superName else null
    }
    return matched
}

private fun enqueueSupertypes(
    info: ClassInfo,
    current: InternalName,
    target: InternalName,
    visited: MutableSet<InternalName>,
    parentOf: MutableMap<InternalName, InternalName?>,
    queue: ArrayDeque<InternalName>,
): Boolean {
    val superName = info.superName
    val found = superName == target || target in info.interfaces
    if (!found) {
        if (superName != null && superName != InternalName.Object && visited.add(superName)) {
            parentOf[superName] = current
            queue.add(superName)
        }
        for (iface in info.interfaces) {
            if (visited.add(iface)) {
                parentOf[iface] = current
                queue.add(iface)
            }
        }
    }
    return found
}

private fun commonArraySuperClass(
    hierarchy: ClassHierarchy,
    type1: InternalName,
    type2: InternalName,
): InternalName {
    val comp1 = TypeDescriptor(type1.value).componentType()
    val comp2 = TypeDescriptor(type2.value).componentType()
    return if (comp1.isReference && comp2.isReference) {
        val commonElem = commonSuperClassInternal(hierarchy, comp1.toInternalName(), comp2.toInternalName())
        commonElem.arrayOf()
    } else {
        InternalName.Object
    }
}

private fun findCommonClassAncestor(
    hierarchy: ClassHierarchy,
    type1: InternalName,
    type2: InternalName,
): InternalName {
    val info1 = hierarchy.resolveOrNullForQuery(type1, listOf(type1))
    val info2 = hierarchy.resolveOrNullForQuery(type2, listOf(type2))
    if (!areConcreteClasses(info1, info2)) {
        return InternalName.Object
    }
    val ancestors1 = collectSuperClassChain(hierarchy, type1, info1)
    return findFirstAncestorInSet(hierarchy, type2, info2, ancestors1)
}

private fun collectSuperClassChain(
    hierarchy: ClassHierarchy,
    startName: InternalName,
    info: ClassInfo?,
): Set<InternalName> {
    val ancestors = HashSet<InternalName>()
    val trail = ArrayList<InternalName>()
    trail.add(startName)
    var current = info?.superName
    while (shouldVisitSuper(current, ancestors)) {
        val target = current!!
        trail.add(target)
        current = hierarchy.resolveOrNullForQuery(target, trail)?.superName
    }
    return ancestors
}

private fun findFirstAncestorInSet(
    hierarchy: ClassHierarchy,
    startName: InternalName,
    info: ClassInfo?,
    ancestors: Set<InternalName>,
): InternalName {
    val visited = HashSet<InternalName>()
    val trail = ArrayList<InternalName>()
    trail.add(startName)
    var current = info?.superName
    var result = InternalName.Object
    var found = false
    while (!found && shouldVisitSuper(current, visited)) {
        val candidate = current!!
        if (candidate in ancestors) {
            result = candidate
            found = true
        } else {
            trail.add(candidate)
            current = hierarchy.resolveOrNullForQuery(candidate, trail)?.superName
        }
    }
    return result
}

private fun areConcreteClasses(
    info1: ClassInfo?,
    info2: ClassInfo?,
): Boolean = info1 != null && info2 != null && !info1.isInterface && !info2.isInterface

private fun shouldVisitSuper(
    current: InternalName?,
    visited: MutableSet<InternalName>,
): Boolean = current != null && current != InternalName.Object && visited.add(current)

private fun buildChain(
    target: InternalName,
    parentOf: Map<InternalName, InternalName?>,
): List<InternalName> {
    val chain = ArrayList<InternalName>()
    var cursor: InternalName? = target
    while (cursor != null) {
        chain.add(cursor)
        cursor = parentOf[cursor]
    }
    chain.reverse()
    return chain
}
