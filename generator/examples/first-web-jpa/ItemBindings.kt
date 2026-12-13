package example.slice.adapter

import com.only4.keel.ddd.endpoint.http.EndpointMvcBinding
import example.slice.contract.endpoints.catalog.AddItemEndpoint
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod

@Configuration(proxyBeanMethods = false)
class ItemBindings {
    @Bean
    fun addItemBinding() = EndpointMvcBinding.json(
        operationName = AddItemEndpoint.OPERATION_NAME,
        requestType = AddItemEndpoint.Request::class,
        responseType = AddItemEndpoint.Response::class,
        method = HttpMethod.POST,
        path = "/catalog/items",
    )
}
