package com.vv456.cart_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InventoryCheckResponse {

    private String productId;
    
    private String productName;
    
    private BigDecimal price;
    
    private Integer availableStock;
    
    private Boolean available;
    
    private String imageUrl;
    
    private String category;
    
    private String description;
}

