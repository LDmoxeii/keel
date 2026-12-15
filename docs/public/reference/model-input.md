# 模型输入

从 `keel new` 创建的项目开始。在 [keel.yaml](keel-yaml.md) 选定模型目录后，用 `*.model.yaml` 按上下文拆分结构，加载器将所有切片装配为一份模型。不要把数据库脚本、生成结果或业务方法体当成第二份输入。

- [聚合与操作示例](../../../model/examples/website-demand.model.yaml)：聚合字段、跨聚合引用、操作输入输出。领域行为可直接写在入库实体中。
- [入口示例](../../../model/examples/website-demand.api.model.yaml)：HTTP 方法、路径与入站事件。入口和业务操作不是同一个元素。
- [共享定义](../../../model/examples/_shared.model.yaml)：与其它切片一起装配。类型清单与技术映射分别见 [配置](keel-yaml.md) 和 [原生映射](db-schema.md)。

修改后检查生成计划和 [源码归属](outputs.md)，用 `keel update --project .` 更新。冲突解决后显式接纳。用 [verify](../commands/verify.md) 核验声明，用项目测试验证行为；[evidence](../commands/evidence.md) 展示设计与基线而非测试结论。

## 值对象的归属与存储

在 `types` 下用 `Bill::Money` 声明聚合局部值对象，包名跟随 Bill 的实体。直接声明 `Money` 则在领域共享包生成一份。聚合字段、所属事件和局部值对象可引用本聚合的类型；不能跨聚合引用局部定义。短名同时命中局部和共享时，字段须写 `Bill::Money` 或 `shared::Money`。只在值字段中引用手写或库类型可以直接写 Kotlin 全限定名（例如 `java.time.Instant`），不生成替身，类型存在性和可用性由消费工程编译验证。这不为外部类型推导数据库列。

持久化映射以声明键为准，写在独立的顶层 `persistence`，可单独存放在另一份模型切片。下例只映射 Bill 的金额：

```yaml
persistence:
  Bill::Money: { kind: json }
```

未映射的值对象可独立使用；聚合列必须显式映射。JSON 投影用独立的 JPA 转换器，领域模块需要 `com.fasterxml.jackson.module:jackson-module-kotlin`。H2 视图和 JPA 使用长度 1000000 的字符串列，业务字段仍为 Money。不要在清单中重复声明模型值对象。

参见 [模型](../../../generator/examples/value-binding/billing.model.yaml)、[映射](../../../generator/examples/value-binding/storage.model.yaml) 和 [独立工程检查](../../../generator/examples/value-binding/check.ps1)。在仓库根目录运行 `pwsh -File generator/examples/value-binding/check.ps1`，使用本地构建的候选和已缓存的 Gradle 依赖，验证换序、再生成、编译、真实存取及同名类型漂移。
