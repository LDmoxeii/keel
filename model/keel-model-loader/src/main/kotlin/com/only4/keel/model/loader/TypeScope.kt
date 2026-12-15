package com.only4.keel.model.loader

/** 只解析模型身份。Kotlin 包名由工程布局决定，不在此猜测。 */
internal class TypeScope(
    private val kinds: Map<String, TypeKind>,
    private val source: (String) -> String,
    private val owner: String? = null,
) {
    fun within(aggregate: String?) = TypeScope(kinds, source, aggregate)

    fun resolve(type: FieldType, file: String, path: String, column: Boolean = false): FieldType {
        fun invalid(detail: String): Nothing =
            throw ModelException(ErrorCode.MODEL_SHAPE, file, path, detail)

        if (column && type !is FieldType.Named) {
            invalid("期望 物理列类型为标量或 types 中的 enum / value-object；实际 ${type.text}")
        }
        return when (type) {
            is FieldType.AggregateId -> invalid("${type.text} 仅用于 Application 操作的直接输入或输出字段")
            is FieldType.ListOf -> FieldType.ListOf(resolve(type.element, file, path))
            is FieldType.MapOf -> FieldType.MapOf(resolve(type.key, file, path), resolve(type.value, file, path))
            is FieldType.Named -> {
                if (type.name in FieldTypeParser.SCALARS) return type
                val resolved = resolveName(type, file, path, column)
                if (column && kinds[resolved.name] == TypeKind.READ_MODEL) {
                    invalid("期望 物理列引用 enum 或 value-object；实际 ${type.name} 是 read-model")
                }
                resolved
            }
        }
    }

    private fun resolveName(type: FieldType.Named, file: String, path: String, column: Boolean): FieldType.Named {
        val name = type.name
        val simple = name.substringAfter("::")
        fun fail(reason: String): Nothing {
            val sites = kinds.keys.filter { it.substringAfter("::") == simple }
                .joinToString { "types.$it (${source("types.$it")})" }
            throw ModelException(
                ErrorCode.UNRESOLVED_REFERENCE, file, path,
                "$reason：$name；" + if (sites.isEmpty()) "已定义 ${kinds.keys.take(10).joinToString()}" else "候选 $sites",
            )
        }

        if ("::" in name) {
            val qualifier = name.substringBefore("::")
            if (qualifier == "shared" && simple in kinds && "::" !in simple && simple !in FieldTypeParser.SCALARS) {
                return FieldType.Named(simple, name)
            }
            if (name !in kinds) fail("引用未解析")
            if (qualifier != owner) fail("聚合局部类型不可见")
            return type
        }
        val local = owner?.let { "$it::$name" }
        if (local != null && local in kinds) {
            if (name in kinds) fail("类型引用歧义，请使用 $local 或 shared::$name")
            return FieldType.Named(local)
        }
        if (name in kinds) return type
        if (kinds.keys.any { it.endsWith("::$name") }) fail("聚合局部类型不可见")
        // Native references provide identity only; they cannot imply a physical column or a declaration.
        if (!column && nativeFqn.matches(name)) return type
        fail("引用未解析")
    }

    private companion object {
        val nativeFqn = Regex("""[A-Za-z_][A-Za-z0-9_]*(\.[A-Za-z_][A-Za-z0-9_]*)+""")
    }
}
