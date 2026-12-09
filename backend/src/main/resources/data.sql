-- ---------------------------------------------------------------------------------------------
-- Addendum A seed - the only production data SlotMind ever ships with. NEVER edit this
-- file for a test: test-specific rows come from the TestData fixture builder (P-04).
--
-- Shape (AC-FND-02): 5 providers, 6 slots, 4 appointments.
--   * exactly TWO slots are OPEN in the whole clinic: SLT-004 (PRV-002, SPECIALIST, +180m)
--     and SLT-005 (PRV-004, GENERAL, +150m).
--   * APT-001 (PRV-001/GENERAL) sits on SLT-001, APT-002 (PRV-001/GENERAL) on SLT-002,
--     APT-003 (PRV-003/PEDIATRIC/URGENT) on SLT-003, APT-004 (PRV-005) on SLT-006.
--   * PRV-002 has no CONFIRMED appointment -> setting it OFFLINE must produce nothing (O3).
--   * PRV-003 is the only PEDIATRIC clinician -> APT-003 has zero alternates (D-5, NO_OPTION).
--   * three providers are BUSY, which must never trigger the loop (D-10).
--
-- All times are relative to boot time so every start_time is in the future (AC-FND-02).
-- ---------------------------------------------------------------------------------------------

INSERT INTO providers (id, name, specialty, status) VALUES
    ('PRV-001', 'Dr. Sarah Chen',    'GENERAL',    'BUSY'),
    ('PRV-002', 'Dr. James Okonkwo', 'SPECIALIST', 'AVAILABLE'),
    ('PRV-003', 'Dr. Priya Sharma',  'PEDIATRIC',  'BUSY'),
    ('PRV-004', 'Dr. Rahul Verma',   'GENERAL',    'AVAILABLE'),
    ('PRV-005', 'Dr. Ananya Iyer',   'SPECIALIST', 'BUSY');

INSERT INTO slots (id, provider_id, start_time, duration_minutes, status, version) VALUES
    ('SLT-001', 'PRV-001', DATEADD('MINUTE',  60, LOCALTIMESTAMP), 30, 'BOOKED', 0),
    ('SLT-002', 'PRV-001', DATEADD('MINUTE', 120, LOCALTIMESTAMP), 30, 'BOOKED', 0),
    ('SLT-003', 'PRV-003', DATEADD('MINUTE',  90, LOCALTIMESTAMP), 45, 'BOOKED', 0),
    ('SLT-004', 'PRV-002', DATEADD('MINUTE', 180, LOCALTIMESTAMP), 30, 'OPEN',   0),
    ('SLT-005', 'PRV-004', DATEADD('MINUTE', 150, LOCALTIMESTAMP), 30, 'OPEN',   0),
    ('SLT-006', 'PRV-005', DATEADD('MINUTE', 240, LOCALTIMESTAMP), 60, 'BOOKED', 0);

INSERT INTO appointments (id, patient_name, appointment_type, status, provider_id, slot_id, duration_minutes, created_at) VALUES
    ('APT-001', 'John Martinez', 'ROUTINE',   'CONFIRMED', 'PRV-001', 'SLT-001', 30, DATEADD('MINUTE', -30, LOCALTIMESTAMP)),
    ('APT-002', 'Emily Watson',  'FOLLOW_UP', 'CONFIRMED', 'PRV-001', 'SLT-002', 30, DATEADD('MINUTE', -25, LOCALTIMESTAMP)),
    ('APT-003', 'Aisha Patel',   'URGENT',    'CONFIRMED', 'PRV-003', 'SLT-003', 30, DATEADD('MINUTE', -20, LOCALTIMESTAMP)),
    ('APT-004', 'Robert Kim',    'ROUTINE',   'CONFIRMED', 'PRV-005', 'SLT-006', 30, DATEADD('MINUTE', -15, LOCALTIMESTAMP));
