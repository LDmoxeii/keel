import com.acme.handler.contract.endpoints.booking.CreateBookingEndpoint
import com.only4.keel.contract.EndpointRequest

fun booking(name: String): EndpointRequest<CreateBookingEndpoint.Response> =
    CreateBookingEndpoint.Request(name)
