package com.vv456.Inventory_service.event;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class LowStockAlertEvent extends InventoryEvent {

    private Long productId;
    private String productName;
    private Integer currentStock;
    private Integer threshold;

    public LowStockAlertEvent(Long productId, String productName, Integer currentStock, Integer threshold) {
        super(null);
        this.productId = productId;
        this.productName = productName;
        this.currentStock = currentStock;
        this.threshold = threshold;
    }
}
