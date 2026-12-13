# shared-entities

Archived Child: keel-domain-authoring

This archive covers only the confirmed acceptance below. The Spec is a snapshot of the confirmed Parent, not an independent Child Spec change or additional acceptance.

- A4: 聚合根和子实体按原完整类名生成到领域模块的入库源码目录，归属为 SHARED。新项目和已有 v2 锁的项目都能用 CLI 和 Gradle 安全更新，清理构建目录后仍能编译。旧构建产物不参与重复编译，目标路径被非受管文件占用时不覆盖。
- A5: 在真实 SHARED 实体上分别演练仅改公司模板、仅改模型、两者同时改：统一调整父类或类注解，紧邻带注解属性插入字段并重映射列。非竞争的手写接口、额外属性、类与字段注解、作用位置、参数、导入、方法和 LF/CRLF 保留且不重复、不串位；连续未提交更新和清理重放收敛。
- A6: 删除或改名被增强成员、身份不明、双方竞争同一父类或注解、导入不安全时不猜测或静默丢弃。真实冲突可定位且锁不前进，解决后可 accept。快照只含纯生成结果，预览不写盘，主动删除不复活，未受管路径和无关 OWNED 文件仍受保护。
- A7: 独立只读核验允许项目父类、接口、额外技术属性、注解及方法。删除业务声明、更改模型类型、长度、必填、唯一性、表列、写入标记、主键分配、关联或转换映射须定位偏差；覆盖错误模板和手改后已 accept 两种路径，不能只对比定制模板本身。

[Parent Spec](spec.md) · [Sources and original brief](archive-source.md) · [Verification](verification.md)
