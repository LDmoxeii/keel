# 模型 DDL 只读投影随 render 输出

## Requirement: ddl-render-projection 单一输入、标准视图路径与方言

通过既有 `keel render` 使用装配后的完整模型和已有 DdlRenderer，把 H2 SQL 写入所选输出根的 `build/keel/views/schema.sql`。基于模型生成真实表、主键、唯一约束、外键和索引。相同输入按字节稳定；模型修改反映到视图。

## Requirement: ddl-read-only-boundary 投影不是迁移或反向输入

DDL 是标准 build 视图，不改入库代码、不推进 lock、不作为应用启动 SQL、不访问或验证真实数据库、不把 SQL 作为模型输入，不新增 CLI 或方言。
