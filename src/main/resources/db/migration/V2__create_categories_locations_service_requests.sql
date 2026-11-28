-- V2: categories, locations and service requests

CREATE TABLE categories (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name        VARCHAR(50)  NOT NULL UNIQUE,
    description VARCHAR(255),
    active      BOOLEAN      NOT NULL DEFAULT TRUE
);

INSERT INTO categories (name, description) VALUES
    ('ELECTRICAL', 'Lights, switches, outlets, fans and other electrical faults'),
    ('PLUMBING',   'Leaking pipes, blocked drains, taps and water problems'),
    ('NETWORK',    'Wi-Fi, LAN ports, network outages and lab connectivity'),
    ('FURNITURE',  'Chairs, tables, cabinets, doors and other furniture damage');

CREATE TABLE locations (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    building    VARCHAR(100) NOT NULL,
    floor       VARCHAR(20),
    room        VARCHAR(50),
    description VARCHAR(255)
);

CREATE TABLE service_requests (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    requester_id     BIGINT        NOT NULL REFERENCES users (id),
    category_id      BIGINT        NOT NULL REFERENCES categories (id),
    location_id      BIGINT        NOT NULL REFERENCES locations (id),
    title            VARCHAR(150)  NOT NULL,
    description      VARCHAR(2000) NOT NULL,
    severity         VARCHAR(20)   NOT NULL,
    affected_people  INTEGER       NOT NULL,
    priority_score   INTEGER       NOT NULL DEFAULT 0,
    priority_level   VARCHAR(20)   NOT NULL DEFAULT 'LOW',
    status           VARCHAR(20)   NOT NULL DEFAULT 'SUBMITTED',
    assigned_staff_id BIGINT       REFERENCES users (id),
    resolution_notes VARCHAR(2000),
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    resolved_at      TIMESTAMPTZ,
    closed_at        TIMESTAMPTZ,

    CONSTRAINT chk_sr_severity CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    CONSTRAINT chk_sr_priority_level CHECK (priority_level IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    CONSTRAINT chk_sr_status CHECK (status IN ('SUBMITTED', 'ASSIGNED', 'IN_PROGRESS', 'RESOLVED', 'CLOSED')),
    CONSTRAINT chk_sr_affected_people CHECK (affected_people >= 1)
);

CREATE INDEX idx_sr_requester_id ON service_requests (requester_id);
CREATE INDEX idx_sr_category_id ON service_requests (category_id);
CREATE INDEX idx_sr_assigned_staff_id ON service_requests (assigned_staff_id);
CREATE INDEX idx_sr_status ON service_requests (status);
