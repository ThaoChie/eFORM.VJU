-- V18: Support UC-AUTH-05 (Hồ sơ cá nhân & Báo sai sót thông tin)
CREATE TABLE IF NOT EXISTS profile_correction_requests (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    field_name VARCHAR(120) NOT NULL,
    field_label VARCHAR(200),
    current_value TEXT,
    requested_value TEXT NOT NULL,
    reason TEXT NOT NULL,
    proof_url TEXT,
    proof_file_name VARCHAR(255),
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    admin_note TEXT,
    reviewed_by BIGINT REFERENCES users(id),
    reviewed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_profile_correction_user_id ON profile_correction_requests(user_id);
CREATE INDEX IF NOT EXISTS idx_profile_correction_status ON profile_correction_requests(status);
