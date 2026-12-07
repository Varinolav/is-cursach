package ru.itmo.fuel.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.fuel.dto.*;
import ru.itmo.fuel.entity.*;
import ru.itmo.fuel.repository.*;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/**
 * Справочники (FR-03): продукты, нефтебазы с запасами, АЗС, группы осей, отсеки с разрешёнными продуктами
 * и долями нагрузки на оси, правила наполнения отсеков. Права на изменение проверяют контроллеры.
 */
@Service
@RequiredArgsConstructor
public class CatalogService {
    private static final Sort BY_ID = Sort.by("id");

    private final ProductRepository products;
    private final DepotRepository depots;
    private final StationRepository stations;
    private final AxleGroupRepository axleGroups;
    private final CompartmentRepository compartments;
    private final CompartmentFillRuleRepository fillRules;

    // ---------- продукты ----------

    public List<ProductDto> products() {
        return products.findAll(BY_ID).stream().map(CatalogService::toDto).toList();
    }

    @Transactional
    public ProductDto saveProduct(Integer id, ProductDto dto) {
        Product p = id == null ? new Product() : products.findById(id).orElseThrow(() -> notFound("Продукт"));
        p.setName(dto.name());
        p.setDensity(dto.density());
        return toDto(products.saveAndFlush(p));
    }

    @Transactional
    public void deleteProduct(int id) {
        products.deleteById(id);
        products.flush();
    }

    private static ProductDto toDto(Product p) {
        return new ProductDto(p.getId(), p.getName(), p.getDensity());
    }

    // ---------- нефтебазы и запасы ----------

    public List<DepotDto> depots() {
        return depots.findAll(BY_ID).stream().map(CatalogService::toDto).toList();
    }

    @Transactional
    public DepotDto saveDepot(Integer id, DepotDto dto) {
        Depot d = id == null ? new Depot() : depots.findById(id).orElseThrow(() -> notFound("Нефтебаза"));
        d.setName(dto.name());
        d.setAddress(dto.address());
        d.setLatitude(dto.latitude());
        d.setLongitude(dto.longitude());
        if (dto.stock() != null) {
            Map<Integer, java.math.BigDecimal> stock = new HashMap<>();
            for (DepotStockDto s : dto.stock()) {
                stock.put(s.productId(), s.availableVolume());
            }
            d.getStock().clear();
            d.getStock().putAll(stock);
        }
        return toDto(depots.saveAndFlush(d));
    }

    @Transactional
    public void deleteDepot(int id) {
        depots.deleteById(id);
        depots.flush();
    }

    private static DepotDto toDto(Depot d) {
        List<DepotStockDto> stock = d.getStock().entrySet().stream()
                .map(e -> new DepotStockDto(e.getKey(), e.getValue()))
                .sorted((a, b) -> a.productId().compareTo(b.productId()))
                .toList();
        return new DepotDto(d.getId(), d.getName(), d.getAddress(), d.getLatitude(), d.getLongitude(), stock);
    }

    // ---------- АЗС ----------

    public List<StationDto> stations() {
        return stations.findAll(BY_ID).stream().map(CatalogService::toDto).toList();
    }

    @Transactional
    public StationDto saveStation(Integer id, StationDto dto) {
        Station s = id == null ? new Station() : stations.findById(id).orElseThrow(() -> notFound("АЗС"));
        s.setName(dto.name());
        s.setAddress(dto.address());
        s.setLatitude(dto.latitude());
        s.setLongitude(dto.longitude());
        s.setServiceMinutes(dto.serviceMinutes());
        return toDto(stations.saveAndFlush(s));
    }

    @Transactional
    public void deleteStation(int id) {
        stations.deleteById(id);
        stations.flush();
    }

    private static StationDto toDto(Station s) {
        return new StationDto(s.getId(), s.getName(), s.getAddress(), s.getLatitude(), s.getLongitude(),
                s.getServiceMinutes());
    }

    // ---------- группы осей ----------

    public List<AxleGroupDto> axleGroups() {
        return axleGroups.findAll(BY_ID).stream().map(CatalogService::toDto).toList();
    }

    @Transactional
    public AxleGroupDto saveAxleGroup(Integer id, AxleGroupDto dto) {
        AxleGroup g = id == null ? new AxleGroup() : axleGroups.findById(id).orElseThrow(() -> notFound("Группа осей"));
        g.setTruckId(dto.truckId());
        g.setName(dto.name());
        g.setEmptyLoad(dto.emptyLoad());
        g.setMaxLoad(dto.maxLoad());
        return toDto(axleGroups.saveAndFlush(g));
    }

    @Transactional
    public void deleteAxleGroup(int id) {
        axleGroups.deleteById(id);
        axleGroups.flush();
    }

    private static AxleGroupDto toDto(AxleGroup g) {
        return new AxleGroupDto(g.getId(), g.getTruckId(), g.getName(), g.getEmptyLoad(), g.getMaxLoad());
    }

    // ---------- отсеки ----------

    public List<CompartmentDto> compartments() {
        return compartments.findAll(BY_ID).stream().map(CatalogService::toDto).toList();
    }

    @Transactional
    public CompartmentDto saveCompartment(Integer id, CompartmentDto dto) {
        Compartment c = id == null ? new Compartment() : compartments.findById(id).orElseThrow(() -> notFound("Отсек"));
        c.setTruckId(dto.truckId());
        c.setNumber(dto.number());
        c.setCapacity(dto.capacity());
        if (dto.productIds() != null) {
            c.getProductIds().clear();
            c.getProductIds().addAll(new HashSet<>(dto.productIds()));
        }
        if (dto.axleLoads() != null) {
            c.getAxleLoadShares().clear();
            for (AxleLoadDto a : dto.axleLoads()) {
                c.getAxleLoadShares().put(a.axleGroupId(), a.loadShare());
            }
        }
        return toDto(compartments.saveAndFlush(c));
    }

    @Transactional
    public void deleteCompartment(int id) {
        compartments.deleteById(id);
        compartments.flush();
    }

    private static CompartmentDto toDto(Compartment c) {
        List<Integer> productIds = c.getProductIds().stream().sorted().toList();
        List<AxleLoadDto> axleLoads = c.getAxleLoadShares().entrySet().stream()
                .map(e -> new AxleLoadDto(e.getKey(), e.getValue()))
                .sorted((a, b) -> a.axleGroupId().compareTo(b.axleGroupId()))
                .toList();
        return new CompartmentDto(c.getId(), c.getTruckId(), c.getNumber(), c.getCapacity(), productIds, axleLoads);
    }

    // ---------- правила наполнения отсеков ----------

    public List<FillRuleDto> fillRules() {
        return fillRules.findAll(BY_ID).stream().map(CatalogService::toDto).toList();
    }

    @Transactional
    public FillRuleDto saveFillRule(Integer id, FillRuleDto dto) {
        CompartmentFillRule r = id == null ? new CompartmentFillRule()
                : fillRules.findById(id).orElseThrow(() -> notFound("Правило наполнения"));
        r.setCompartmentId(dto.compartmentId());
        r.setPurpose(dto.purpose());
        r.setMinVolume(dto.minVolume());
        r.setMaxVolume(dto.maxVolume());
        return toDto(fillRules.saveAndFlush(r));
    }

    @Transactional
    public void deleteFillRule(int id) {
        fillRules.deleteById(id);
        fillRules.flush();
    }

    private static FillRuleDto toDto(CompartmentFillRule r) {
        return new FillRuleDto(r.getId(), r.getCompartmentId(), r.getPurpose(), r.getMinVolume(), r.getMaxVolume());
    }

    private static BusinessException notFound(String what) {
        return BusinessException.notFound(what);
    }
}
