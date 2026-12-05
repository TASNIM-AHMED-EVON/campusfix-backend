-- V5: feedback. After a request is CLOSED, the person who reported it can rate the work (1-5 stars).
-- One feedback per request (UNIQUE). Deleting a request removes its feedback, because feedback has no meaning without it.

CREATE TABLE feedback (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    request_id BIGINT      NOT NULL UNIQUE REFERENCES service_requests (id) ON DELETE CASCADE,
    user_id    BIGINT      NOT NULL REFERENCES users (id),
    rating     INTEGER     NOT NULL,
    comment    VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_feedback_rating CHECK (rating BETWEEN 1 AND 5)
);

CREATE INDEX idx_feedback_user_id ON feedback (user_id);
