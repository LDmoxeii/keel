# 改模型时保留已有实现

## 从计划到业务验证

1. 看已有差异、`keel.lock` 和计划。输入或模板有变化、计划过期或无法证明新鲜度时，执行 `keelPlan`，核对生成器、模板、产物类型、根目录、路径、冲突策略与归属。结构遗漏先改输入，不补平行骨架。
2. 首次写入 `CHECKED_IN_SOURCE` 时，`SKIP` 保护已有文件。已有工程想预览更新，用 `keel update --project . --dry-run`；实际更新用 `keelUpdate` 或 `keel update --project .`，不必先单独提交模型。CLI 要用与 Gradle 相同的扩展，每个 JAR 对应一个 `--plugin`。
3. 合并比较旧纯生成结果、当前工作区、新纯生成结果。不要把手写源码当作旧基线。基线无法重放或归属不允许修改时，先查锁定版本、输入和文件差异，不要删锁重新接管。
4. 文本冲突会留下标记，锁不推进。对照两侧意图解决全部冲突。输入未再变化时执行 `keelAccept` 或 `keel accept --project .`；模型、模板或扩展再变则先重新更新。无冲突的更新不需要接纳。连续更新期间保留本地待处理快照，不提交它。
5. 核对差异，再更新一次确认无意外改动。运行 `keel verify --project .` 核验受管声明，再用项目测试证明业务行为。例如给实体加字段后，实际调用已有方法并断言持久化结果，不能只查方法名还在不在。模型、配置、锁与入库源码一起交付。

## 编辑权限按声明判断

- `SHARED`：根与子实体、工厂、命令和处理器等可维护手写逻辑。行为写进实体；普通业务属性的写入方法保持私有，身份与关联的写入方法为模块内可见。可选的公开无参成员 `onCreate`、`onDeleted` 优先于扩展；迁移调用点时避免重复执行。
- 清单中的业务枚举属于共享源码，保留全限定名、业务方法、常量和转换编号。字段派生的局部枚举由构建重建。
- `ANNOTATED`：Endpoint、Query、Capability 消息及嵌套载荷只增补声明注解和安全导入。保留操作身份、标记、字段顺序、类型、可空性与默认值。
- 不手改 `OWNED`、`GENERATED_SOURCE` 或 `GENERATED_RESOURCE`。构建产物包括 HTTP/RPC 接线。`endpoint-client` 封装出站适配器，不是新的业务层。

## 项目持久化

业务字段直接声明。仅主键使用 `allocation`：`uuid7`（默认）、`assigned` 或 `database-identity`。企业父类、审计、版本与租户等原生 JPA 映射用 `templates.overrideDirs` 下的 `aggregate/entity.kt.peb`，特例用项目 Kotlin 代码。`S*` 与 `build/keel/views/schema.sql` 不含项目自有列，需另写查询；用 Hibernate 实测写入和隔离。
