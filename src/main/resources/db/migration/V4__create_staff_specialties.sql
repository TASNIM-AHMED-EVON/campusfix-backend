-- V4: staff specialties, a many-to-many link between maintenance staff (users) and categories.
-- The composite primary key doubles as the replication-required key and stops duplicate links.
-- Link rows have no business meaning on their own, so deleting a user or category removes its links.

CREATE TABLE staff_specialties (
    staff_id    BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    category_id BIGINT NOT NULL REFERENCES categories (id) ON DELETE CASCADE,
    PRIMARY KEY (staff_id, category_id)
);

CREATE INDEX idx_staff_specialties_category_id ON staff_specialties (category_id);
