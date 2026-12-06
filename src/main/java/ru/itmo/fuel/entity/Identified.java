package ru.itmo.fuel.entity;

/** Сущность с целочисленным идентификатором (для общего CRUD-контроллера). */
public interface Identified {
    Integer getId();

    void setId(Integer id);
}
