package example.slice.adapter.endpoints.catalog

import com.only4.keel.ddd.core.Mediator
import com.only4.keel.ddd.core.application.endpoint.EndpointHandler
import example.slice.application.commands.catalog.AddItemCmd
import example.slice.contract.endpoints.catalog.AddItemEndpoint
import org.springframework.stereotype.Service

@Service
class AddItemEndpointHandler : EndpointHandler<AddItemEndpoint.Request, AddItemEndpoint.Response> {
    override fun handle(request: AddItemEndpoint.Request): AddItemEndpoint.Response {
        val result = Mediator.commands.send(AddItemCmd.Request(code = request.code))
        return AddItemEndpoint.Response(code = "handler:" + result.code)
    }
}
