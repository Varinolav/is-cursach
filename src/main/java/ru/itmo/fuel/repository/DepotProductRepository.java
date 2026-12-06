package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.itmo.fuel.entity.DepotProduct;

public interface DepotProductRepository extends JpaRepository<DepotProduct, DepotProduct.Key> {
}
