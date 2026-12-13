# entity-members

Archived Child: keel-domain-authoring

This archive covers only the confirmed acceptance below. The Spec is a snapshot of the confirmed Parent, not an independent Child Spec change or additional acceptance.

- A8: 成员方法在重新生成后保留，且能修改实体私有状态。新聚合不再默认生成 Behavior.kt，也不强制提供空回调。已有手写扩展不丢失，实际迁移后没有重复实现。按实际访问需要收紧 setter，工厂、JPA、身份分配、关联和 OwnedEntityList 仍可用。
- A9: 分别验证只有成员回调、只有扩展回调、两者都有、两者都没有及存在代理对象的场景。成员优先，有效回调只执行一次，异常向外传播。对支持的源码形式，分析器识别出的调用关系与运行时一致。

[Parent Spec](spec.md) · [Sources and original brief](archive-source.md) · [Verification](verification.md)
