package ru.itmo.fuel.controller;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import ru.itmo.fuel.entity.Identified;

import java.util.List;

/**
 * Общий контроллер справочника: просмотр доступен всем вошедшим пользователям,
 * изменение — только администратору (FR-03).
 */
public abstract class CrudController<T extends Identified> {

    protected abstract JpaRepository<T, Integer> repository();

    @GetMapping
    public List<T> list() {
        return repository().findAll(Sort.by("id"));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public T create(@RequestBody T entity) {
        entity.setId(null);
        return repository().saveAndFlush(entity);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public T update(@PathVariable Integer id, @RequestBody T entity) {
        entity.setId(id);
        return repository().saveAndFlush(entity);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void delete(@PathVariable Integer id) {
        repository().deleteById(id);
        repository().flush();
    }
}
