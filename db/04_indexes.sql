

-- UC-02: пересчёт остатка в отсеке после каждого слива и проверка полного
-- слива в триггере; UC-01: остаток в отсеке перед каждым участком маршрута
CREATE INDEX delivery_load_idx ON delivery (compartment_load_id);

-- UC-01, UC-02: поставки рейса через его остановки -- проверка плана,
-- не более двух одновременных сливов, условия завершения рейса
CREATE INDEX delivery_stop_idx ON delivery (stop_id);

-- UC-01, UC-02: исполнение строки заявки -- суммарный объём при планировании
-- и пересчёт статуса заявки после приёмки
CREATE INDEX delivery_line_idx ON delivery (request_line_id);

-- UC-01, UC-02: строки заявки -- просмотр заявки и пересчёт её статуса
CREATE INDEX request_line_request_idx ON request_line (request_id);

-- UC-01: запрет пересекающихся рейсов машины и водителя, поиск свободных
-- машин и водителей; условие planned_end > начала интервала отсекает прошлые рейсы
CREATE INDEX trip_truck_time_idx ON trip (truck_id, planned_end);
CREATE INDEX trip_driver_time_idx ON trip (driver_id, planned_end);

-- UC-01: заявки, ожидающие планирования; частичный индекс содержит только
-- поданные и частично исполненные заявки
CREATE INDEX fuel_request_pending_idx ON fuel_request (created_at)
    WHERE status IN ('submitted', 'partially_done');

-- UC-01: заявки своей АЗС для оператора, новые первыми
CREATE INDEX fuel_request_station_idx ON fuel_request (station_id, created_at);

-- История операций над выбранным объектом
CREATE INDEX operation_log_entity_idx ON operation_log (entity_type, entity_id);
