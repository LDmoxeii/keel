package example.slice.application

import example.slice.domain._share.meta.catalog_item.SCatalogItem

fun itemWithCode(code: String) = SCatalogItem.predicate { item -> item.code eq code }
