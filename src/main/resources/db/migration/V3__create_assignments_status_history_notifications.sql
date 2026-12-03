-- V3: assignments, status history and notifications

CREATE TABLE assignments (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    request_id       BIGINT       NOT NULL REFERENCES service_requests (id),
    staff_id         BIGINT       NOT NULL REFERENCES users (id),
    assigned_by      BIGINT       NOT NULL REFERENCES users (id),
    assigned_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    accepted_at      TIMESTAMPTZ,
    rejected_at      TIMESTAMPTZ,
    rejection_reason VARCHAR(500)
);

CREATE INDEX idx_assignments_request_id ON assignments (request_id);
CREATE INDEX idx_assignments_staff_id ON assignments (staff_id);

CREATE TABLE status_history (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    request_id BIGINT      NOT NULL REFERENCES service_requests (id),
    old_status VARCHAR(20),
    new_status VARCHAR(20) NOT NULL,
    changed_by BIGINT      NOT NULL REFERENCES users (id),
    changed_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    remarks    VARCHAR(500),

    CONSTRAINT chk_sh_old_status CHECK (old_status IS NULL
        OR old_status IN ('SUBMITTED', 'ASSIGNED', 'IN_PROGRESS', 'RESOLVED', 'CLOSED')),
    CONSTRAINT chk_sh_new_status CHECK (new_status
        IN ('SUBMITTED', 'ASSIGNED', 'IN_PROGRESS', 'RESOLVED', 'CLOSED'))
);

CREATE INDEX idx_status_history_request_id ON status_history (request_id);

CREATE TABLE notifications (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    BIGINT       NOT NULL REFERENCES users (id),
    request_id BIGINT       REFERENCES service_requests (id),
    title      VARCHAR(100) NOT NULL,
    message    VARCHAR(500) NOT NULL,
    is_read    BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_notifications_user_read ON notifications (user_id, is_read);
