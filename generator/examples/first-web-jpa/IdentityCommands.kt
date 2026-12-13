package example.slice.application

import com.only4.keel.ddd.core.Mediator
import example.slice.application.commands.catalog.LinkItemCmd
import example.slice.domain._share.meta.receipt.SReceipt
import example.slice.domain.aggregates.catalog_item.factory.CatalogItemFactory
import example.slice.domain.aggregates.link_record.factory.LinkRecordFactory
import example.slice.domain.aggregates.receipt.factory.ReceiptFactory
import example.slice.domain.aggregates.voucher.factory.VoucherFactory

fun addItem(code: String): String {
    val item = Mediator.factories.create(CatalogItemFactory.Payload(code))
    check(java.util.UUID.fromString(item.id.value).version() == 7)
    check(Mediator.factories.create(VoucherFactory.Payload(17L, code)).id == 17L)
    check(Mediator.factories.create(ReceiptFactory.Payload(code)).id == null)
    return "command:" + code
}

fun linkItem(command: LinkItemCmd.Request): LinkItemCmd.Response {
    val receipt = checkNotNull(Mediator.repositories.findOne(SReceipt.predicate { it.id eq command.receiptId }))
    val link = Mediator.factories.create(
        LinkRecordFactory.Payload(checkNotNull(receipt.id), command.voucherId, command.itemId),
    )
    return LinkItemCmd.Response(link.receiptId, link.voucherId)
}
