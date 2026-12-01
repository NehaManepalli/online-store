package com.example.store.inventory.mockservices;

import com.example.store.inventory.dtos.CreateReservationRequest;
import com.example.store.inventory.dtos.ReservationItem;
import com.example.store.inventory.dtos.ReservationResult;
import com.example.store.inventory.entities.Product;
import com.example.store.inventory.entities.Reservation;
import com.example.store.inventory.entities.ReservationStatus;
import com.example.store.inventory.exceptions.ConflictException;
import com.example.store.inventory.exceptions.InsufficientStockException;
import com.example.store.inventory.exceptions.InvalidReservationException;
import com.example.store.inventory.exceptions.ResourceNotFoundException;
import com.example.store.inventory.repositories.ProductRepository;
import com.example.store.inventory.repositories.ReservationRepository;
import com.example.store.inventory.repositories.StockRepository;
import com.example.store.inventory.services.ReservationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.Assertions;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class ReservationServiceTest {
    @Mock
    ReservationRepository reservationRepository;

    @Mock
    ProductRepository productRepository;

    @Mock
    StockRepository stockRepository;

    @InjectMocks
    ReservationService reservationService;

    @Test
    public void testCreateReservationHappyPath(){
        List<ReservationItem> items = List.of(new ReservationItem(1L,3),new ReservationItem(2L,4));
        CreateReservationRequest request = new CreateReservationRequest(1L,items);

        when(reservationRepository.findByOrderId(1L)).thenReturn(List.of());
        when(stockRepository.decrementIfAvailable(1L,3)).thenReturn(1);
        when(stockRepository.decrementIfAvailable(2L,4)).thenReturn(1);

        List<Reservation> reservations = List.of(new Reservation(1L,1L,3),new Reservation(1L,2L,4));

        when(reservationRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        ReservationResult result = reservationService.createReservation(request);
        verify(reservationRepository, times(1)).saveAll(anyList());
       Assertions.assertTrue(result.result());
       Assertions.assertEquals(2,result.reservations().size());

    }


    @Test
    public void testDuplicateProductIds(){
        List<ReservationItem> items = List.of(new ReservationItem(1L,3),new ReservationItem(1L,4));
        CreateReservationRequest request = new CreateReservationRequest(1L,items);

        Assertions.assertThrows(InvalidReservationException.class,() -> reservationService.createReservation(request));
    }

    @Test
    public void testInsufficientStock(){
        List<ReservationItem> items = List.of(new ReservationItem(1L,3),new ReservationItem(2L,4));
        CreateReservationRequest request = new CreateReservationRequest(1L,items);

        when(reservationRepository.findByOrderId(1L)).thenReturn(List.of());
        when(stockRepository.decrementIfAvailable(1L,3)).thenReturn(0);
        when(productRepository.findById(1L)).thenReturn(Optional.of(new Product(1L, "dummy", new BigDecimal(5))));

        Assertions.assertThrows(InsufficientStockException.class, () -> reservationService.createReservation(request));

        verify(reservationRepository,never()).saveAll(anyList());
    }

    @Test
    public void testUnknownProduct(){
        List<ReservationItem> items = List.of(new ReservationItem(1L,3),new ReservationItem(2L,4));
        CreateReservationRequest request = new CreateReservationRequest(1L,items);

        when(reservationRepository.findByOrderId(1L)).thenReturn(List.of());
        when(stockRepository.decrementIfAvailable(1L,3)).thenReturn(0);
        when(productRepository.findById(1L)).thenReturn(Optional.empty());

        Assertions.assertThrows(ResourceNotFoundException.class, ()-> reservationService.createReservation(request));

        verify(reservationRepository, never()).saveAll(anyList());
    }

    @Test
    public void testConflict(){
        List<ReservationItem> items = List.of(new ReservationItem(1L,3),new ReservationItem(2L,4));
        CreateReservationRequest request = new CreateReservationRequest(1L,items);

        when(reservationRepository.findByOrderId(1L)).thenReturn(List.of(new Reservation(1L,1L,3, ReservationStatus.RELEASED)));

        Assertions.assertThrows(ConflictException.class, ()-> reservationService.createReservation(request));

        verify(reservationRepository, never()).saveAll(anyList());
        verifyNoInteractions(stockRepository);
    }

    @Test
    public void testExistingReservation(){
        List<ReservationItem> items = List.of(new ReservationItem(1L,3),new ReservationItem(2L,4));
        CreateReservationRequest request = new CreateReservationRequest(1L,items);

        when(reservationRepository.findByOrderId(1L)).thenReturn(List.of(new Reservation(1L,1L,3, ReservationStatus.RESERVED)));

        ReservationResult result = reservationService.createReservation(request);
        Assertions.assertFalse(result.result());

        verify(reservationRepository, never()).saveAll(anyList());
        verifyNoInteractions(stockRepository);
    }
}
