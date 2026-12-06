package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.itmo.fuel.entity.Product;
import ru.itmo.fuel.repository.ProductRepository;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController extends CrudController<Product> {
    private final ProductRepository repository;

    @Override
    protected JpaRepository<Product, Integer> repository() {
        return repository;
    }
}
