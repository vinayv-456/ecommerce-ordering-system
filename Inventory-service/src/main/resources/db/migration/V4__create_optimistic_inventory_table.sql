-- Create optimistic_inventory table for demonstrating optimistic locking
CREATE TABLE optimistic_inventory (
    product_id BIGINT PRIMARY KEY,
    available_quantity INT NOT NULL DEFAULT 0,
    reserved_quantity INT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_optimistic_inventory_product 
        FOREIGN KEY (product_id) 
        REFERENCES products(id) 
        ON DELETE CASCADE
);

-- Insert test data for demos (reusing existing products)
INSERT INTO optimistic_inventory (product_id, available_quantity, reserved_quantity, version)
SELECT id, 100, 0, 0 
FROM products 
WHERE id IN (1, 2)
ON DUPLICATE KEY UPDATE 
    available_quantity = 100,
    reserved_quantity = 0;
