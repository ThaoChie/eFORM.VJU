-- V21: Migrate legacy CLASS_DEPUTY role records to CLASS_LEADER while preserving position_title
UPDATE users
SET position_title = COALESCE(NULLIF(TRIM(position_title), ''), 'Lớp phó'),
    role = 'CLASS_LEADER'
WHERE role = 'CLASS_DEPUTY';

UPDATE signature_logs
SET signer_role = 'CLASS_LEADER'
WHERE signer_role = 'CLASS_DEPUTY';
