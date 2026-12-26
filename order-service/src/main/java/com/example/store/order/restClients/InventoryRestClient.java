package com.example.store.order.restClients;

import com.example.store.order.dtos.CreateReservationRequest;
import com.example.store.order.dtos.ErrorResponse;
import com.example.store.order.dtos.ProductResponse;
import com.example.store.order.dtos.ReservationResult;
import com.example.store.order.exceptions.ConflictException;
import com.example.store.order.exceptions.EntityNotFoundException;
import com.example.store.order.exceptions.InventoryServiceException;
import com.example.store.order.exceptions.ReservationConflictException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

@Component
public class InventoryRestClient {

    private final RestClient inventoryClient;
    private final ObjectMapper objectMapper;

    public InventoryRestClient(RestClient inventoryClient){
        this.inventoryClient = inventoryClient;
        this.objectMapper = new ObjectMapper();
    }

    public ProductResponse getProductById(Long productId){
        try {
            ProductResponse productResponse = inventoryClient.get()
                    .uri("/api/products/{id}", productId)
                    .retrieve()
                    .onStatus(
                            status -> status.value() == 404,
                            ((request, response) -> {
                                throw new EntityNotFoundException("No product found for id : " + productId);
                            })
                    )
                    .onStatus(
                            HttpStatusCode::is5xxServerError,
                            ((request, response) -> {
                                throw new InventoryServiceException("Inventory service encountered an error");
                            })
                    )
                    .body(ProductResponse.class);
            if(productResponse == null){
                throw new IllegalStateException("Empty response from inventory service");
            }
            return productResponse;
        } catch (ResourceAccessException e) {
            throw new InventoryServiceException("Unable to communication with inventory service",e);
        }
    }

    public ReservationResult reserveProducts(CreateReservationRequest reservationRequest){
        try {
            ReservationResult reservationResult = inventoryClient.post()
                    .uri("/api/reservations")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(reservationRequest)
                    .retrieve()
                    .onStatus(
                            status -> status.value() == 404,
                            ((request, response) -> {
                                throw new EntityNotFoundException("No product found");
                            })
                    )
                    .onStatus(
                            status -> status.value() == 409,
                            ((request, response) -> {
                                ErrorResponse errorResponse = objectMapper.readValue(response.getBody(),ErrorResponse.class);
                                if("INSUFFICIENT_STOCK".equals(errorResponse.errorCode())) {
                                    throw new ReservationConflictException("Stock reservation conflict",e);
                                }
                                else if("RESERVATION_RELEASED".equals(errorResponse.errorCode())){
                                    throw new ConflictException("Reservation already released");
                                }
                                else if("RESERVATION_PAYLOAD_MISMATCH".equals(errorResponse.errorCode())){
                                    throw new ReservationConflictException("Reservation payload mismatch with existing",e);
                                }
                                else if("DUPLICATE_RESERVATION".equals(errorResponse.errorCode())){
                                    throw new ReservationConflictException("Duplicate reservation",e);
                                } else {

                                }
                            })
                    ).onStatus(
                            HttpStatusCode::is5xxServerError,
                            ((request, response) -> {
                                throw new InventoryServiceException("Inventory service encountered an error");
                            })
                    )
                    .body(ReservationResult.class);
            if(reservationResult == null){
                throw new InventoryServiceException("Inventory service returned null response");
            }
            return reservationResult;
        } catch(ResourceAccessException e){
            throw new InventoryServiceException("Unable to communicate with inventory service",e);
        }

    }

    public void releaseProducts(Long orderId){
        try {
            inventoryClient.delete()
                    .uri("/api/reservations/{orderId}",orderId)
                    .retrieve()
                    .onStatus(
                            HttpStatusCode::is5xxServerError,
                            ((request, response) -> {
                                throw new InventoryServiceException("Inventory service encountered an error");
                            })
                    )
                    .toBodilessEntity();
        } catch (ResourceAccessException e){
            throw new InventoryServiceException("Unable to communicate with inventory service",e);
        }
    }
}
