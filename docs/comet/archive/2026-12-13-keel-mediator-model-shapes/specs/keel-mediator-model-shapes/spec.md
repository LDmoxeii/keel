# 同步内部操作与标准分页从模型直接生成

## Requirement: internal-empty-request 没有字段的同步内部消息

无有效请求字段的内部同步 Command、Query、Capability 使用每操作独立单例消息，不使用共享 EmptyRequest。Handler 按真实 Kotlin 消息类型分发；有字段、可靠或跨边界用途不从同步单例规则推导新编解码行为。

## Requirement: internal-unit-result 没有业务结果的内部命令

模型没有业务结果的内部 Command 用 `Unit`，不造空 DTO；业务有结果仍用类型化结构。保留行为链和事务；内部结果不决定 HTTP 请求是否读 body、响应是否 204。

## Requirement: standard-page-by-element 标准分页从筛选和元素推导

声明标准分页时，由模型的业务筛选和元素类型产生页码、页大小、总数、列表的壳；不把任意列表猜成分页，非标准形态显式表示。证明默认页行为及真实官网分页数据；内外边界需要时各自使用类型化契约，不迫使手写每份标准分页壳。
