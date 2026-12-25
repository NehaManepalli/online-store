package com.example.store.order.restClients;

import com.example.store.order.dtos.CreateReservationRequest;
import com.example.store.order.dtos.ProductResponse;
import com.example.store.order.dtos.ReservationResult;
import com.example.store.order.exceptions.EntityNotFoundException;
import com.example.store.order.exceptions.InventoryServiceException;
import com.example.store.order.exceptions.ReservationConflictException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

@Component
@RequiredArgsConstructor
public class InventoryRestClient {

    private final RestClient inventoryClient;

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
                                throw new ReservationConflictException("Stock reservation conflict");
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
