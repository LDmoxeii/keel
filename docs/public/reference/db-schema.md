# DB Schema

The model slice is the source of truth for persistence shape and logical field semantics. Keel derives DDL from the structured model. Existing DDL and database metadata may be inspected, but they are never inputs to model mapping. Generator behavior is not inferred from database comments.

## Model-Declared Persistence Shape

The model slice declares aggregate tables, field types, physical column names, nullability, defaults, references, and constraints. For example:

```yaml
contexts:
  publishing: {}
aggregates:
  Author:
    context: publishing
    table: author
    fields:
      id:
        type: uuid
  Content:
    context: publishing
    table: content
    fields:
      id:
        type: uuid
      authorId:
        type: uuid
        column: author_id
        references: Author
        required: true
        description: Content author
      title:
        type: string
        required: true
    unique:
      - columns: [authorId, title]
```

Unique constraint field names are mapped through each field's physical column name. The model's `id` field identifies aggregate identity, and the generated DDL reflects its declared field and constraint shape.

## Field Semantics

- `type` identifies the field's scalar, enum, or Value Object type.
- `references` names the logical aggregate target for an aggregate reference. A database foreign key alone does not establish that model reference or grant cross-aggregate write access.
- `allocation` applies only to the primary key: `uuid7` (default), `assigned` or `database-identity`.
- `description` is human-readable text, not mapping input.

Model fields can also declare `required`, `default`, length/precision, and an explicit physical `column`. These declarations do not replace primary-key, foreign-key, unique-constraint, or index facts.

## 公司模板与实际表

`keel.yaml` 选择项目相对目录：

```yaml
templates:
  preset: ddd-default
  overrideDirs: [codegen/templates]
```

将预设的完整 `aggregate/entity.kt.peb` 复制到该目录的同名相对路径，保留构造、列、约束与关联，仅把类头末尾的 `) {` 改为下面这一行：

```pebble
) : example.nativeproof.{% if typeName == "Ticket" %}SharedRow{% else %}AuditedRow{% endif %}() {
```

[原生持久化示例](../../../generator/examples/native-persistence/check.ps1)用项目提供的 `@MappedSuperclass` 引入审计和 `@Version`，仅 Ticket 使用共享表租户映射。项目负责监听器、会话租户、权限和含技术列的唯一键。不默认提供租户过滤、软删除或审计赋值。模板与模型一起入库；只改模板也先 `keelUpdate`，检查冲突后再接纳，不能用接纳代替更新。

模型声明的长度、必填、唯一键是业务约束。`S*` 查询元模型和 `build/keel/views/schema.sql` 只投影模型结构，不读取父类或项目附加列；额外查询使用项目映射。H2 DDL 是只读视图，不是启动脚本、迁移或反向输入。计划说明预期，源码核验检查实际声明，不证明数据库行为；使用 Hibernate 自动建表和真实边界写入验证物理约束。
