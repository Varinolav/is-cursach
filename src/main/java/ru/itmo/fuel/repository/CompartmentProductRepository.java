package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.itmo.fuel.entity.CompartmentProduct;

public interface CompartmentProductRepository extends JpaRepository<CompartmentProduct, CompartmentProduct.Key> {
}
