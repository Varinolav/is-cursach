package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.itmo.fuel.entity.Product;

public interface ProductRepository extends JpaRepository<Product, Integer> {
}
