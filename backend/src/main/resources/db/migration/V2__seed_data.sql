-- Synthetic demo seed data ONLY (no real patient data or real secrets)

-- Demo users (Spring Security DelegatingPasswordEncoder; demo {noop} passwords for Phase 1 local dev)
INSERT INTO users (username, password, full_name, role) VALUES
    ('coordinator', '{noop}coordinator123', 'Alex Rivera (Clinic Coordinator)', 'COORDINATOR'),
    ('reviewer', '{noop}reviewer123', 'Dr. Morgan Lee (Medical Reviewer)', 'REVIEWER');

-- Synthetic patients
INSERT INTO patients (mrn, full_name, dob, insurer_name, member_id) VALUES
    ('SYN-1001', 'Jordan Mercer', '1984-05-14', 'Apex Health Plan', 'APX-884120'),
    ('SYN-1002', 'Elena Vance', '1976-11-02', 'Apex Health Plan', 'APX-552914'),
    ('SYN-1003', 'Marcus Sterling', '1991-03-27', 'Apex Health Plan', 'APX-319044');

-- Synthetic Knee MRI prior auth cases
INSERT INTO cases (
    case_number, patient_id, procedure_code, procedure_name, insurer_name,
    prior_auth_required, clinical_notes, draft_request, status, decision_notes,
    created_by, decided_by, created_at, updated_at, submitted_at, decided_at
) VALUES
(
    'PA-2026-0001',
    (SELECT id FROM patients WHERE mrn = 'SYN-1001'),
    '73721',
    'Knee MRI without contrast',
    'Apex Health Plan',
    TRUE,
    'Patient reports persistent right knee medial joint line pain and catching for 8 weeks following a twisting injury. Completed 6 weeks of physical therapy and oral NSAIDs with minimal relief. Positive McMurray test on exam; plain radiographs negative for fracture.',
    'Requesting prior authorization for right Knee MRI without contrast (CPT 73721) for Jordan Mercer (Member APX-884120). Patient has failed 6 weeks of conservative therapy (PT + NSAIDs), has mechanical symptoms (catching) and positive McMurray test, and negative baseline X-rays.',
    'SUBMITTED',
    NULL,
    (SELECT id FROM users WHERE username = 'coordinator'),
    NULL,
    NOW() - INTERVAL '2 days',
    NOW() - INTERVAL '1 day',
    NOW() - INTERVAL '1 day',
    NULL
),
(
    'PA-2026-0002',
    (SELECT id FROM patients WHERE mrn = 'SYN-1002'),
    '73721',
    'Knee MRI without contrast',
    'Apex Health Plan',
    TRUE,
    'Left knee swelling and instability after recreational tennis 3 weeks ago. Started home rest and ice; no formal physical therapy documented yet. Baseline X-ray ordered today.',
    'Draft request for left Knee MRI without contrast (CPT 73721) for Elena Vance. Pending confirmation of conservative therapy duration and baseline radiograph results.',
    'DRAFT',
    NULL,
    (SELECT id FROM users WHERE username = 'coordinator'),
    NULL,
    NOW() - INTERVAL '1 day',
    NOW() - INTERVAL '12 hours',
    NULL,
    NULL
),
(
    'PA-2026-0003',
    (SELECT id FROM patients WHERE mrn = 'SYN-1003'),
    '73721',
    'Knee MRI without contrast',
    'Apex Health Plan',
    TRUE,
    'Chronic right knee pain for 10 weeks with locking episodes. Completed 6 weeks supervised physical therapy without improvement. Weight-bearing radiographs show mild joint space narrowing, no acute fracture.',
    'Prior authorization request for right Knee MRI without contrast (CPT 73721) for Marcus Sterling (Member APX-319044) due to persistent locking episodes despite 6 weeks of supervised PT and negative acute X-ray findings.',
    'APPROVED',
    'Meets Apex Health Plan Knee MRI policy criteria: >= 6 weeks conservative therapy, mechanical locking, and baseline radiographs documented.',
    (SELECT id FROM users WHERE username = 'coordinator'),
    (SELECT id FROM users WHERE username = 'reviewer'),
    NOW() - INTERVAL '5 days',
    NOW() - INTERVAL '3 days',
    NOW() - INTERVAL '4 days',
    NOW() - INTERVAL '3 days'
);

-- Criteria results for PA-2026-0001
INSERT INTO criteria_results (case_id, criterion_code, criterion_label, met, supporting_quote) VALUES
    ((SELECT id FROM cases WHERE case_number = 'PA-2026-0001'), 'CONSERVATIVE_TX', 'At least 4-6 weeks of conservative therapy (PT, NSAIDs, or activity modification)', TRUE, 'Completed 6 weeks of physical therapy and oral NSAIDs with minimal relief.'),
    ((SELECT id FROM cases WHERE case_number = 'PA-2026-0001'), 'BASELINE_XRAY', 'Baseline plain radiographs performed prior to MRI', TRUE, 'plain radiographs negative for fracture.'),
    ((SELECT id FROM cases WHERE case_number = 'PA-2026-0001'), 'CLINICAL_FINDING', 'Persistent pain, mechanical symptoms, or positive physical exam finding', TRUE, 'persistent right knee medial joint line pain and catching for 8 weeks... Positive McMurray test on exam');

-- Criteria results for PA-2026-0002
INSERT INTO criteria_results (case_id, criterion_code, criterion_label, met, supporting_quote) VALUES
    ((SELECT id FROM cases WHERE case_number = 'PA-2026-0002'), 'CONSERVATIVE_TX', 'At least 4-6 weeks of conservative therapy (PT, NSAIDs, or activity modification)', FALSE, 'Started home rest and ice; no formal physical therapy documented yet.'),
    ((SELECT id FROM cases WHERE case_number = 'PA-2026-0002'), 'BASELINE_XRAY', 'Baseline plain radiographs performed prior to MRI', FALSE, 'Baseline X-ray ordered today.'),
    ((SELECT id FROM cases WHERE case_number = 'PA-2026-0002'), 'CLINICAL_FINDING', 'Persistent pain, mechanical symptoms, or positive physical exam finding', TRUE, 'Left knee swelling and instability after recreational tennis 3 weeks ago.');

-- Criteria results for PA-2026-0003
INSERT INTO criteria_results (case_id, criterion_code, criterion_label, met, supporting_quote) VALUES
    ((SELECT id FROM cases WHERE case_number = 'PA-2026-0003'), 'CONSERVATIVE_TX', 'At least 4-6 weeks of conservative therapy (PT, NSAIDs, or activity modification)', TRUE, 'Completed 6 weeks supervised physical therapy without improvement.'),
    ((SELECT id FROM cases WHERE case_number = 'PA-2026-0003'), 'BASELINE_XRAY', 'Baseline plain radiographs performed prior to MRI', TRUE, 'Weight-bearing radiographs show mild joint space narrowing, no acute fracture.'),
    ((SELECT id FROM cases WHERE case_number = 'PA-2026-0003'), 'CLINICAL_FINDING', 'Persistent pain, mechanical symptoms, or positive physical exam finding', TRUE, 'Chronic right knee pain for 10 weeks with locking episodes.');

-- Audit log entries
INSERT INTO audit_log (case_id, actor_username, actor_role, action, details, created_at) VALUES
    ((SELECT id FROM cases WHERE case_number = 'PA-2026-0001'), 'coordinator', 'COORDINATOR', 'CASE_CREATED', 'Created case PA-2026-0001 for CPT 73721 (prior auth required: true)', NOW() - INTERVAL '2 days'),
    ((SELECT id FROM cases WHERE case_number = 'PA-2026-0001'), 'coordinator', 'COORDINATOR', 'CASE_SUBMITTED', 'Submitted case PA-2026-0001 for reviewer decision', NOW() - INTERVAL '1 day'),
    ((SELECT id FROM cases WHERE case_number = 'PA-2026-0002'), 'coordinator', 'COORDINATOR', 'CASE_CREATED', 'Created draft case PA-2026-0002 for CPT 73721 (prior auth required: true)', NOW() - INTERVAL '1 day'),
    ((SELECT id FROM cases WHERE case_number = 'PA-2026-0003'), 'coordinator', 'COORDINATOR', 'CASE_CREATED', 'Created case PA-2026-0003 for CPT 73721 (prior auth required: true)', NOW() - INTERVAL '5 days'),
    ((SELECT id FROM cases WHERE case_number = 'PA-2026-0003'), 'coordinator', 'COORDINATOR', 'CASE_SUBMITTED', 'Submitted case PA-2026-0003 for reviewer decision', NOW() - INTERVAL '4 days'),
    ((SELECT id FROM cases WHERE case_number = 'PA-2026-0003'), 'reviewer', 'REVIEWER', 'CASE_DECIDED', 'Decision: APPROVED. Meets Apex Health Plan Knee MRI policy criteria.', NOW() - INTERVAL '3 days');
