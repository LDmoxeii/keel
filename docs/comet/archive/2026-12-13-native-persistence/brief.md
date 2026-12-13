# native-persistence

Archived Child: keel-domain-authoring

This archive covers only the confirmed acceptance below. The Spec is a snapshot of the confirmed Parent, not an independent Child Spec change or additional acceptance.

- A12: 用公司模板一次补齐项目自有原生映射，业务模型不声明纯技术字段。证明父类属性可持久化、原生版本并发冲突有效、审计由项目负责且无重复赋值。仅显式选择共享表隔离的映射启用 Hibernate 租户区分，不额外启动 Keel 租户赋值器。
- A13: 在真实 JPA/H2 中用两个租户验证列表、条件、按 ID 直接读取及同租户写入，拒绝跨租户读改删、必需租户缺失、租户身份不符及错误会话复用。覆盖访客切换和异常还原；未覆盖的访问路径保留必要的显式限制。

[Parent Spec](spec.md) · [Sources and original brief](archive-source.md) · [Verification](verification.md)
