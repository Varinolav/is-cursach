-- Создание объектов базы данных в текущей схеме пользователя
-- Запуск: psql -h pg -d studs -f create.sql


-- Перечислимые типы

CREATE TYPE request_status AS ENUM (
    'draft', 'submitted', 'planned', 'in_progress', 'partially_done', 'done',
    'cancelled');
CREATE TYPE trip_status AS ENUM (
    'draft', 'approved', 'loading', 'ready', 'in_progress', 'suspended',
    'completed', 'cancelled');
CREATE TYPE residual_action AS ENUM ('no_residual', 'return_to_depot');
CREATE TYPE discharge_mode AS ENUM ('full', 'metered');
CREATE TYPE fill_purpose AS ENUM ('loading', 'transit');
CREATE TYPE delivery_status AS ENUM (
    'planned', 'arrived', 'admitted', 'discharging', 'measured', 'accepted',
    'partially_accepted', 'rejected', 'cancelled');
CREATE TYPE deviation_type AS ENUM (
    'loading_mismatch', 'product_shortage', 'insufficient_space',
    'product_mismatch', 'equipment_failure', 'delay', 'other');
CREATE TYPE deviation_status AS ENUM ('open', 'decided', 'closed');
CREATE TYPE deviation_decision AS ENUM (
    'wait', 'reschedule', 'cancel_delivery', 'partial_discharge');

-- Справочники

CREATE TABLE product (
    id      serial PRIMARY KEY,
    name    varchar(50)  NOT NULL UNIQUE,
    density numeric(4,3) NOT NULL CHECK (density > 0)
);

CREATE TABLE depot (
    id        serial PRIMARY KEY,
    name      varchar(100) NOT NULL UNIQUE,
    address   varchar(200) NOT NULL,
    latitude  numeric(8,6) NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude numeric(9,6) NOT NULL CHECK (longitude BETWEEN -180 AND 180)
);

CREATE TABLE depot_product (
    depot_id         int            NOT NULL REFERENCES depot,
    product_id       int            NOT NULL REFERENCES product,
    available_volume numeric(10,1)  NOT NULL CHECK (available_volume >= 0),
    PRIMARY KEY (depot_id, product_id)
);

CREATE TABLE station (
    id              serial PRIMARY KEY,
    name            varchar(100) NOT NULL UNIQUE,
    address         varchar(200) NOT NULL,
    latitude        numeric(8,6) NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude       numeric(9,6) NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    service_minutes int          NOT NULL CHECK (service_minutes > 0)
);

CREATE TABLE app_role (
    id   serial PRIMARY KEY,
    name varchar(100) NOT NULL UNIQUE
);

CREATE TABLE app_user (
    id            serial PRIMARY KEY,
    login         varchar(50)  NOT NULL UNIQUE,
    password_hash varchar(100) NOT NULL,
    full_name     varchar(150) NOT NULL,
    role_id       int          NOT NULL REFERENCES app_role,
    station_id    int REFERENCES station,
    depot_id      int REFERENCES depot,
    is_active     boolean      NOT NULL DEFAULT true
);

CREATE TABLE operation_log (
    id           bigserial PRIMARY KEY,
    user_id      int REFERENCES app_user,
    performed_at timestamptz NOT NULL DEFAULT now(),
    action       varchar(50) NOT NULL,
    entity_type  varchar(50) NOT NULL,
    entity_id    bigint      NOT NULL,
    details      jsonb
);

CREATE TABLE tank (
    id               serial PRIMARY KEY,
    station_id       int          NOT NULL REFERENCES station,
    product_id       int          NOT NULL REFERENCES product,
    number           smallint     NOT NULL CHECK (number > 0),
    capacity         numeric(9,1) NOT NULL CHECK (capacity > 0),
    current_volume   numeric(9,1) NOT NULL CHECK (current_volume >= 0),
    available_volume numeric(9,1) NOT NULL CHECK (available_volume >= 0),
    measured_at      timestamptz  NOT NULL,
    UNIQUE (station_id, number),
    CONSTRAINT tank_volume_chk
        CHECK (current_volume + available_volume <= capacity)
);

-- Бензовозы

CREATE TABLE truck (
    id           serial PRIMARY KEY,
    reg_number   varchar(15) NOT NULL UNIQUE,
    is_available boolean     NOT NULL DEFAULT true
);

CREATE TABLE truck_parameters (
    truck_id       int PRIMARY KEY REFERENCES truck ON DELETE CASCADE,
    curb_mass      numeric(8,1) NOT NULL CHECK (curb_mass > 0),
    max_gross_mass numeric(8,1) NOT NULL,
    has_pump       boolean      NOT NULL,
    has_meter      boolean      NOT NULL,
    CONSTRAINT truck_mass_chk CHECK (max_gross_mass > curb_mass)
);

ALTER TABLE truck
    ADD CONSTRAINT truck_parameters_required
    FOREIGN KEY (id) REFERENCES truck_parameters (truck_id)
    DEFERRABLE INITIALLY DEFERRED;

CREATE TABLE axle_group (
    id         serial PRIMARY KEY,
    truck_id   int          NOT NULL REFERENCES truck ON DELETE CASCADE,
    name       varchar(50)  NOT NULL,
    empty_load numeric(8,1) NOT NULL CHECK (empty_load >= 0),
    max_load   numeric(8,1) NOT NULL,
    UNIQUE (truck_id, name),
    CONSTRAINT axle_group_load_chk CHECK (max_load > empty_load)
);

CREATE TABLE compartment (
    id       serial PRIMARY KEY,
    truck_id int          NOT NULL REFERENCES truck ON DELETE CASCADE,
    number   smallint     NOT NULL CHECK (number > 0),
    capacity numeric(9,1) NOT NULL CHECK (capacity > 0),
    UNIQUE (truck_id, number)
);

CREATE TABLE compartment_product (
    compartment_id int NOT NULL REFERENCES compartment ON DELETE CASCADE,
    product_id     int NOT NULL REFERENCES product,
    PRIMARY KEY (compartment_id, product_id)
);

CREATE TABLE compartment_axle_load (
    compartment_id int          NOT NULL REFERENCES compartment ON DELETE CASCADE,
    axle_group_id  int          NOT NULL REFERENCES axle_group ON DELETE CASCADE,
    load_share     numeric(4,3) NOT NULL
                   CHECK (load_share > 0 AND load_share <= 1),
    PRIMARY KEY (compartment_id, axle_group_id)
);

CREATE TABLE compartment_fill_rule (
    id             serial PRIMARY KEY,
    compartment_id int          NOT NULL REFERENCES compartment ON DELETE CASCADE,
    purpose        fill_purpose NOT NULL,
    min_volume     numeric(9,1) NOT NULL CHECK (min_volume >= 0),
    max_volume     numeric(9,1) NOT NULL,
    CONSTRAINT fill_rule_range_chk CHECK (min_volume <= max_volume)
);

-- Заявки

CREATE TABLE fuel_request (
    id           serial PRIMARY KEY,
    station_id   int            NOT NULL REFERENCES station,
    status       request_status NOT NULL DEFAULT 'draft',
    created_at   timestamptz    NOT NULL DEFAULT now(),
    submitted_at timestamptz,
    comment      text,
    CONSTRAINT fuel_request_submitted_chk
        CHECK (status = 'draft' OR submitted_at IS NOT NULL)
);

CREATE TABLE request_line (
    id               serial PRIMARY KEY,
    request_id       int          NOT NULL REFERENCES fuel_request,
    tank_id          int          NOT NULL REFERENCES tank,
    min_volume       numeric(9,1) NOT NULL CHECK (min_volume > 0),
    max_volume       numeric(9,1) NOT NULL,
    preferred_volume numeric(9,1),
    window_start     timestamptz  NOT NULL,
    window_end       timestamptz  NOT NULL,
    needs_pump       boolean      NOT NULL DEFAULT false,
    CONSTRAINT request_line_volume_chk CHECK (min_volume <= max_volume),
    CONSTRAINT request_line_preferred_chk
        CHECK (preferred_volume BETWEEN min_volume AND max_volume),
    CONSTRAINT request_line_window_chk CHECK (window_start < window_end)
);

-- Рейсы и их исполнение

CREATE TABLE trip (
    id              serial PRIMARY KEY,
    truck_id        int         NOT NULL REFERENCES truck,
    driver_id       int         NOT NULL REFERENCES app_user,
    depot_id        int         NOT NULL REFERENCES depot,
    status          trip_status NOT NULL DEFAULT 'draft',
    planned_start   timestamptz NOT NULL,
    planned_end     timestamptz NOT NULL,
    actual_start    timestamptz,
    actual_end      timestamptz,
    residual_action residual_action,
    CONSTRAINT trip_planned_chk CHECK (planned_start < planned_end),
    CONSTRAINT trip_actual_chk CHECK (actual_end >= actual_start),
    CONSTRAINT trip_completed_chk
        CHECK (status <> 'completed'
               OR (actual_end IS NOT NULL AND residual_action IS NOT NULL))
);

CREATE TABLE compartment_load (
    id             serial PRIMARY KEY,
    trip_id        int            NOT NULL REFERENCES trip,
    compartment_id int            NOT NULL REFERENCES compartment,
    product_id     int            NOT NULL REFERENCES product,
    discharge_mode discharge_mode NOT NULL,
    planned_volume numeric(9,1)   NOT NULL CHECK (planned_volume > 0),
    actual_volume  numeric(9,1)   CHECK (actual_volume >= 0),
    current_volume numeric(9,1)   NOT NULL DEFAULT 0 CHECK (current_volume >= 0),
    UNIQUE (trip_id, compartment_id)
);

CREATE TABLE trip_stop (
    id              serial PRIMARY KEY,
    trip_id         int         NOT NULL REFERENCES trip,
    station_id      int         NOT NULL REFERENCES station,
    seq_no          smallint    NOT NULL CHECK (seq_no > 0),
    planned_arrival timestamptz NOT NULL,
    actual_arrival  timestamptz,
    UNIQUE (trip_id, seq_no)
);

CREATE TABLE delivery (
    id                  serial PRIMARY KEY,
    stop_id             int             NOT NULL REFERENCES trip_stop,
    request_line_id     int             NOT NULL REFERENCES request_line,
    compartment_load_id int             NOT NULL REFERENCES compartment_load,
    status              delivery_status NOT NULL DEFAULT 'planned',
    planned_volume      numeric(9,1)    NOT NULL CHECK (planned_volume > 0),
    dispensed_volume    numeric(9,1)    CHECK (dispensed_volume >= 0),
    accepted_volume     numeric(9,1)    CHECK (accepted_volume >= 0),
    started_at          timestamptz,
    finished_at         timestamptz,
    posted_at           timestamptz,
    CONSTRAINT delivery_time_chk CHECK (finished_at >= started_at),
    CONSTRAINT delivery_posted_chk
        CHECK (posted_at IS NULL
               OR (status IN ('accepted', 'partially_accepted')
                   AND accepted_volume IS NOT NULL))
);

CREATE TABLE deviation (
    id            serial PRIMARY KEY,
    trip_id       int              NOT NULL REFERENCES trip,
    delivery_id   int REFERENCES delivery,
    type          deviation_type   NOT NULL,
    description   text             NOT NULL,
    status        deviation_status NOT NULL DEFAULT 'open',
    decision      deviation_decision,
    result        text,
    registered_at timestamptz      NOT NULL DEFAULT now(),
    decided_at    timestamptz,
    closed_at     timestamptz,
    CONSTRAINT deviation_decision_chk
        CHECK (status = 'open'
               OR (decision IS NOT NULL AND decided_at IS NOT NULL)),
    CONSTRAINT deviation_closed_chk
        CHECK ((status = 'closed') = (closed_at IS NOT NULL)),
    CONSTRAINT deviation_time_chk
        CHECK (decided_at >= registered_at AND closed_at >= decided_at)
);
