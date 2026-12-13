# 持续再生成与冲突处理

从 `regeneration/keel-regeneration` 中的更新引擎 `KeelUpdateEngine` 和接纳引擎 `KeelAcceptEngine` 入手。排查合并问题时，先分清三份内容：

| 合并输入 | 含义 |
| --- | --- |
| `Base` | 上一次生成器的纯输出，不含手写改动。 |
| `Ours` | 工作区中的实际文件，可能已有手写逻辑和人工解决的冲突。 |
| `Theirs` | 生成器按当前输入重新渲染的纯输出。 |

需要历史基线时，不能用工作区文件或本次渲染结果冒充旧基线。若无法核实基线，验证引擎会在写入源码、快照或 `keel.lock` 之前停止。历史基线重放是产品能力，不等于保留旧版接口。

涉及导入或注解冲突时，核对[局部合并契约](../../../../docs/comet/specs/keel-kotlin-import-merge/spec.md)和 `KotlinDeclarationMergeTest`。除比较合并文本外，还要通过实际命令验证：重复更新结果稳定，双方竞争修改时明确报告冲突，失败时锁文件不推进。
