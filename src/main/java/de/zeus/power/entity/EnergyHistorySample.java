package de.zeus.power.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

@Entity
@Table(indexes = @Index(name = "idx_energy_history_time", columnList = "timestampMillis"))
public class EnergyHistorySample {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long timestampMillis;
    private int productionW;
    private int gridImportW;
    private int gridExportW;
    private int batteryChargeW;
    private int batteryDischargeW;
    private int stateOfCharge;
    private boolean gridToBattery;
    private boolean productionToBattery;

    protected EnergyHistorySample() {}

    public EnergyHistorySample(long timestampMillis, int productionW, int gridImportW, int gridExportW,
                               int batteryChargeW, int batteryDischargeW, int stateOfCharge,
                               boolean gridToBattery, boolean productionToBattery) {
        this.timestampMillis = timestampMillis;
        this.productionW = productionW;
        this.gridImportW = gridImportW;
        this.gridExportW = gridExportW;
        this.batteryChargeW = batteryChargeW;
        this.batteryDischargeW = batteryDischargeW;
        this.stateOfCharge = stateOfCharge;
        this.gridToBattery = gridToBattery;
        this.productionToBattery = productionToBattery;
    }

    public Long getId() { return id; }
    public long getTimestampMillis() { return timestampMillis; }
    public int getProductionW() { return productionW; }
    public int getGridImportW() { return gridImportW; }
    public int getGridExportW() { return gridExportW; }
    public int getBatteryChargeW() { return batteryChargeW; }
    public int getBatteryDischargeW() { return batteryDischargeW; }
    public int getStateOfCharge() { return stateOfCharge; }
    public boolean isGridToBattery() { return gridToBattery; }
    public boolean isProductionToBattery() { return productionToBattery; }
}