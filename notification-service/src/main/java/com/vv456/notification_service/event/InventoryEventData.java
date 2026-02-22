package com.vv456.notification_service.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class InventoryEventData {

    private String type;
    private Long orderId;
    private Long productId;
    private String productName;
    private Integer currentStock;
    private Integer threshold;
    private Instant timestamp;
}
