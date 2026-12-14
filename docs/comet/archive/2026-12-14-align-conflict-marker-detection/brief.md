# 目标

让持续再生成和源码核验一致识别真实冲突，避免把合法分隔线当成冲突。

# 范围

## 目录结构

### 修改

regeneration/keel-regeneration 中的共享扫描规则与回归测试；tooling/keel-cli 和 tooling/keel-gradle-plugin 中的消费端测试。

# 非目标

不改三方合并策略、锁格式或退出码约定，不引入完整语言解析器。

# 验收示例

1. 块注释中的缩进 `========== report` 等普通分隔线不触发冲突；同一合法样例的 observe 完整性与 verify 结果不因该分隔线改变。
2. 识别带缩进的标准冲突，以及只残留 `||||||| keel:base` 等 Keel 实际产生的单行标记，verify 返回 3，observe 标记图不完整。
3. update 和 accept 拒绝带残留标记的受管源码且不推进锁；正常分隔线不阻塞，使用正反例核对四个入口。
