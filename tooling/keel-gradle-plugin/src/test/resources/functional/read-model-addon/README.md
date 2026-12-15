# 外置读模型消费夹具

从 Keel 仓库根运行：

```powershell
./gradlew.bat :tooling:keel-gradle-plugin:test --tests '*ReadModelAddonFunctionalTest' --max-workers=2
```

TestKit 会复制项目、替换本地功能测试仓库地址、注入待测 Gradle 插件，并传入本次构建的 `generatorApiJar` 和 `repositoryJar`。这是测试工程，不是发布坐标。默认只生成写聚合、标准仓储和普通 Query。仓储所需的 JPA 依赖由消费工程显式提供；读模型不增加应用依赖。

- 在副本中先运行 `keelGenerate`，再用 `keelPlan :adapter:compileKotlin :adapter:inspectConsumer keelAgentSnapshot` 观察基线。
- 加 `-PreadModel` 时根项目将独立的 `:addon` 放入 `keelPipeline`。该模块仅编译依赖生成器 API，以 ServiceLoader 暴露 `order-views/order-card`。它从规范模型选择 `Order` 已声明的必填字符串属性，模板输出 `demo.adapter.views.OrderCard`。不读取实体源码、不写盘。
- 只将 `read-field.txt` 的 `title` 改为 `reference`，保持该参数重建；去掉参数重建即为停用。对照 `build/keel/plan.json`、`build/keel/agent/{capabilities,ownership}.json`、`build/keel/generated-source-managed-roots.json` 和 adapter 的 Kotlin 源码及 class 文件。不必运行 clean。
- 复用时保留 `addon/` 的服务声明和模板资源、必需输入以及当前工程的 adapter 模块角色。示例只选一个 Order 的文本字段，不推导关联导航或指定查询技术。
