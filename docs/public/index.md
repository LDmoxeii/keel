# Keel 使用入口

要看一次模型变更如何保留已有业务逻辑，从[可执行示例](../../README.md)开始。要在自己的工程操作，按下表选择对应资料。

| 你要做什么 | 从哪里开始 |
| --- | --- |
| 创建工程或更新现有项目 | [命令行操作](commands/index.md) · [新建工程](commands/new.md) |
| 修改领域结构 | [模型切片](reference/model-input.md) · [项目配置](reference/keel-yaml.md) · [枚举](reference/enum-manifest.md) · [值对象](reference/value-object-manifest.md) |
| 判断哪些文件可以编辑 | [生成计划](reference/plan-json.md) · [源码归属](reference/outputs.md) |
| 接入 Gradle | [插件参考](reference/gradle-plugin.md) · [生成与更新任务](generator/generation-tasks.md) |
| 判断请求如何执行、失败后谁负责恢复 | [事务、事件与 Endpoint](reference/runtime.md) |
| 核对持久化映射 | [项目模板与原生映射](reference/db-schema.md) · [运行时数据库资源](reference/runtime-database-schema.md) |
| 判断模型是否同步、源码是否漂移 | [模型与生成基线](commands/evidence.md) · [受管声明核验](commands/verify.md) |
| 排查实际代码结构 | [结构观测](commands/observe.md) · [分析证据](generator/analysis-evidence.md) · [分析产物](reference/analysis-outputs.md) |
| 让智能体读取当前工程 | [项目快照与事实分区](reference/agent-api.md) |

模型表达受管结构，生成器根据模型生成候选源码，再生成引擎负责合并。运行时执行业务代码，分析器核对声明、观测结构。即使结构核验通过，仍需用工程测试验证业务结果。
