package com.vv456.Inventory_service.repository;

import com.vv456.Inventory_service.entities.InventoryReservation;
import com.vv456.Inventory_service.entities.InventoryReservation.ReservationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InventoryReservationRepository extends JpaRepository<InventoryReservation, Long> {

    List<InventoryReservation> findByOrderId(Long orderId);

    List<InventoryReservation> findByOrderIdAndStatus(Long orderId, ReservationStatus status);

    Optional<InventoryReservation> findByOrderIdAndProductId(Long orderId, Long productId);

    boolean existsByOrderIdAndStatus(Long orderId, ReservationStatus status);

    @Modifying
    @Query("UPDATE InventoryReservation r SET r.status = :newStatus WHERE r.orderId = :orderId AND r.status = :currentStatus")
    int updateStatusByOrderId(@Param("orderId") Long orderId, 
                              @Param("currentStatus") ReservationStatus currentStatus,
                              @Param("newStatus") ReservationStatus newStatus);
}
