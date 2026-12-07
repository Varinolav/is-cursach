package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.itmo.fuel.entity.CompartmentProduct;

import java.util.List;

public interface CompartmentProductRepository extends JpaRepository<CompartmentProduct, CompartmentProduct.Key> {
    List<CompartmentProduct> findByCompartmentId(Integer compartmentId);
}
