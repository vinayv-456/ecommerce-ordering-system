package com.vv456.Inventory_service.monitoring;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes HikariCP pool status for hands-on lab and debugging.
 * Accessible at GET /actuator/pool-status (permitted via actuator/** in SecurityConfig).
 */
@RestController
@RequestMapping("/actuator")
public class PoolStatusController {

    @Autowired
    private DataSource dataSource;

    @GetMapping("/pool-status")
    public Map<String, Object> poolStatus() {
        if (!(dataSource instanceof HikariDataSource hds)) {
            return Map.of("error", "DataSource is not HikariCP", "type", dataSource.getClass().getName());
        }
        HikariPoolMXBean pool = hds.getHikariPoolMXBean();
        return Map.of(
                "active", pool.getActiveConnections(),
                "idle", pool.getIdleConnections(),
                "total", pool.getTotalConnections(),
                "threadsAwaiting", pool.getThreadsAwaitingConnection());
    }
}
