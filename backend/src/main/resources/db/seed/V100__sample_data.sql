-- Sample data for local runs and the walkthrough demo. Loaded only by the "local" Spring profile.
-- All people and businesses are fictional.

insert into adjuster (id, name) values
    (1, 'Ananya Rao'),
    (2, 'Vikram Mehta'),
    (3, 'Farah Siddiqui');

insert into repairer (id, name, city) values
    (1, 'Sharma Auto Works', 'New Delhi'),
    (2, 'Coastal Motors', 'Chennai'),
    (3, 'Western Express Garage', 'Mumbai'),
    (4, 'Speedline Motors', 'Kolkata'),          -- delivery to this repairer always fails (slice 7)
    (5, 'Lion City Autobody', 'Singapore'),
    (6, 'Desert Star Auto', 'Dubai');

insert into policy (id, number, holder_name, vehicle_registration, cover_type, start_date, end_date, status, limit_amount, excess_amount, currency) values
    (1,  'POL-MTR-10001', 'Kavita Sharma',       'DL 8C AF 4521', 'COMPREHENSIVE',     '2026-02-01', '2027-01-31', 'ACTIVE',    400000.00,  2500.00, 'INR'),
    (2,  'POL-MTR-10002', 'Arjun Nair',          'MH 02 DN 7781', 'COMPREHENSIVE',     '2026-05-15', '2027-05-14', 'ACTIVE',    600000.00,  5000.00, 'INR'),
    (3,  'POL-MTR-10003', 'Meera Kapoor',        'DL 4C BK 9012', 'COMPREHENSIVE',     '2026-01-10', '2027-01-09', 'ACTIVE',    900000.00,  5000.00, 'INR'),
    (4,  'POL-MTR-10004', 'Sanjay Patil',        'MH 12 KL 3345', 'COMPREHENSIVE',     '2026-03-01', '2027-02-28', 'ACTIVE',    500000.00,     0.00, 'INR'),
    (5,  'POL-MTR-10005', 'Pooja Verma',         'UP 16 CD 2210', 'COMPREHENSIVE',     '2026-06-01', '2027-05-31', 'ACTIVE',    400000.00,  2500.00, 'INR'),
    (6,  'POL-MTR-10006', 'Imran Qureshi',       'DL 1C Z 5567',  'THIRD_PARTY_ONLY',  '2026-01-01', '2026-12-31', 'ACTIVE',    750000.00,     0.00, 'INR'),
    (7,  'POL-MTR-10007', 'Neha Joshi',          'MH 04 GH 6612', 'COMPREHENSIVE',     '2025-12-01', '2026-11-30', 'ACTIVE',    350000.00,  2000.00, 'INR'),
    (8,  'POL-MTR-10008', 'Deepak Malhotra',     'HR 26 DK 8890', 'COMPREHENSIVE',     '2026-03-01', '2027-02-28', 'CANCELLED', 500000.00,  2500.00, 'INR'),
    (9,  'POL-MTR-10009', 'Sneha Kulkarni',      'MH 14 EF 4478', 'COMPREHENSIVE',     '2025-11-01', '2026-10-31', 'ACTIVE',    400000.00,  2500.00, 'INR'),
    (10, 'POL-MTR-10010', 'Aditya Bansal',       'DL 9C AQ 3301', 'COMPREHENSIVE',     '2026-04-15', '2027-04-14', 'ACTIVE',    150000.00,  2500.00, 'INR'),
    (11, 'POL-MTR-10011', 'Lakshmi Menon',       'KA 05 MN 2234', 'COMPREHENSIVE',     '2026-07-01', '2027-06-30', 'ACTIVE',    500000.00,  2500.00, 'INR'),
    (12, 'POL-MTR-10012', 'Rohan Iyer',          'DL 3C AB 1234', 'COMPREHENSIVE',     '2026-04-01', '2027-03-31', 'ACTIVE',    500000.00,  5000.00, 'INR'),
    (13, 'POL-MTR-10013', 'Karthik Subramanian', 'TN 09 BX 7710', 'COMPREHENSIVE',     '2026-02-20', '2027-02-19', 'ACTIVE',    450000.00,  2500.00, 'INR'),
    (14, 'POL-MTR-10014', 'Ritu Banerjee',       'WB 02 AK 5521', 'COMPREHENSIVE',     '2026-05-01', '2027-04-30', 'ACTIVE',    400000.00,  2500.00, 'INR'),
    (15, 'POL-MTR-10015', 'Suresh Reddy',        'TS 08 EQ 9034', 'COMPREHENSIVE',     '2026-03-10', '2027-03-09', 'ACTIVE',    600000.00,  5000.00, 'INR'),
    (16, 'POL-MTR-10016', 'Ananth Ghosh',        'WB 06 CJ 1189', 'COMPREHENSIVE',     '2026-01-15', '2027-01-14', 'ACTIVE',    300000.00,  2000.00, 'INR'),
    (17, 'POL-MTR-10017', 'Divya Pillai',        'KL 07 CF 6623', 'COMPREHENSIVE',     '2026-02-01', '2027-01-31', 'ACTIVE',    350000.00,  2000.00, 'INR'),
    (18, 'POL-PRP-20001', 'Farhan Shaikh',       null,            'PROPERTY_STANDARD', '2026-01-01', '2026-12-31', 'ACTIVE',   2500000.00, 10000.00, 'INR'),
    (19, 'POL-PRP-20002', 'Gayathri Raman',      null,            'PROPERTY_STANDARD', '2026-06-01', '2027-05-31', 'ACTIVE',   4000000.00, 25000.00, 'INR'),
    (20, 'POL-MTR-30001', 'Tan Wei Ming',        'SGX 1234 A',    'COMPREHENSIVE',     '2026-03-01', '2027-02-28', 'ACTIVE',     20000.00,   500.00, 'SGD'),
    (21, 'POL-MTR-30002', 'Priya Nathan',        'SKL 5678 B',    'COMPREHENSIVE',     '2026-01-01', '2026-12-31', 'ACTIVE',     25000.00,   500.00, 'SGD'),
    (22, 'POL-MTR-40001', 'Omar Haddad',         'DXB A 45821',   'COMPREHENSIVE',     '2026-02-01', '2027-01-31', 'ACTIVE',     60000.00,  1000.00, 'AED'),
    (23, 'POL-MTR-40002', 'Aisha Rahman',        'DXB K 77310',   'COMPREHENSIVE',     '2026-05-01', '2027-04-30', 'ACTIVE',     50000.00,  1000.00, 'AED'),
    (24, 'POL-MTR-10024', 'Bikash Das',          'WB 20 Z 4410',  'THIRD_PARTY_ONLY',  '2026-04-01', '2027-03-31', 'ACTIVE',    750000.00,     0.00, 'INR'),
    (25, 'POL-PRP-20003', 'Harpreet Gill',       null,            'PROPERTY_STANDARD', '2026-01-01', '2026-12-31', 'ACTIVE',   1500000.00, 10000.00, 'INR');

insert into claim (id, number, type, status, market, currency, policy_id, assigned_adjuster_id, repairer_id,
                   claimant_name, claimant_phone, claimant_email, incident_date, incident_location, loss_type,
                   incident_description, reported_at, reserve_amount, paid_amount) values
    (1,  'MC-2026-0001', 'MOTOR', 'OPEN',          'IN_NORTH', 'INR', 1,  1, 1,    'Kavita Sharma',       '+91 98110 23456', 'kavita.sharma@example.com',   '2026-12-12', 'Ring Road, Lajpat Nagar, New Delhi',   'OWN_DAMAGE',   'Rear-ended at a traffic signal; rear bumper and tail lamp damaged.',                     '2026-12-13 09:20+05:30',  25000.00,     0.00),
    (2,  'MC-2026-0002', 'MOTOR', 'UNDER_REVIEW',  'IN_WEST',  'INR', 2,  1, 3,    'Arjun Nair',          '+91 98200 31245', 'arjun.nair@example.com',      '2026-11-28', 'Western Express Highway, Andheri, Mumbai', 'OWN_DAMAGE', 'Side-swiped by a truck while changing lanes; both left doors dented.',                 '2026-11-29 11:05+05:30',  40000.00,     0.00),
    (3,  'MC-2026-0003', 'MOTOR', 'AWAITING_INFO', 'IN_NORTH', 'INR', 3,  1, null, 'Meera Kapoor',        '+91 98731 55120', 'meera.kapoor@example.com',    '2026-11-18', 'Sector 18 market parking, Noida',      'THEFT',        'Vehicle stolen from a market car park; police report filed.',                         '2026-11-19 08:40+05:30', 300000.00,     0.00),
    (4,  'MC-2026-0004', 'MOTOR', 'APPROVED',      'IN_WEST',  'INR', 4,  1, 3,    'Sanjay Patil',        '+91 98220 47810', 'sanjay.patil@example.com',    '2026-11-10', 'FC Road, Pune',                        'OWN_DAMAGE',   'Hit a road divider in heavy rain; front bumper and radiator damaged.',                '2026-11-11 10:30+05:30',  60000.00,     0.00),
    (5,  'MC-2026-0005', 'MOTOR', 'SETTLED',       'IN_NORTH', 'INR', 5,  1, 1,    'Pooja Verma',         '+91 98990 12873', 'pooja.verma@example.com',     '2026-10-22', 'Indirapuram, Ghaziabad',               'OWN_DAMAGE',   'Scraped a pillar in a basement car park; both right-side doors scratched.',           '2026-10-23 12:00+05:30',  42500.00, 42500.00),
    (6,  'MC-2026-0006', 'MOTOR', 'DECLINED',      'IN_NORTH', 'INR', 6,  1, null, 'Imran Qureshi',       '+91 98100 66421', 'imran.qureshi@example.com',   '2026-11-25', 'Connaught Place, New Delhi',           'OWN_DAMAGE',   'Own vehicle damaged after hitting a lamp post.',                                      '2026-11-26 15:45+05:30',      0.00,     0.00),
    (7,  'MC-2026-0007', 'MOTOR', 'CLOSED',        'IN_WEST',  'INR', 7,  1, 3,    'Neha Joshi',          '+91 98330 72019', 'neha.joshi@example.com',      '2026-09-14', 'Bandra Kurla Complex, Mumbai',         'OWN_DAMAGE',   'Windscreen cracked by falling debris from a construction site.',                      '2026-09-15 09:10+05:30',  18000.00, 18000.00),
    (8,  'MC-2026-0008', 'MOTOR', 'UNDER_REVIEW',  'IN_NORTH', 'INR', 8,  1, 1,    'Deepak Malhotra',     '+91 98111 90834', 'deepak.malhotra@example.com', '2026-12-02', 'Golf Course Road, Gurugram',           'OWN_DAMAGE',   'Front-end collision at an intersection.',                                             '2026-12-03 18:25+05:30',  50000.00,     0.00),
    (9,  'MC-2026-0009', 'MOTOR', 'UNDER_REVIEW',  'IN_WEST',  'INR', 9,  1, 3,    'Sneha Kulkarni',      '+91 98500 28364', 'sneha.kulkarni@example.com',  '2026-11-05', 'Baner, Pune',                          'OWN_DAMAGE',   'Reversed into a gate; tailgate and rear parking sensors damaged.',                    '2026-11-06 10:00+05:30',  30000.00,     0.00),
    (10, 'MC-2026-0010', 'MOTOR', 'UNDER_REVIEW',  'IN_NORTH', 'INR', 10, 1, 1,    'Aditya Bansal',       '+91 98186 40517', 'aditya.bansal@example.com',   '2026-11-30', 'NH-48, Mahipalpur, New Delhi',         'OWN_DAMAGE',   'Multi-vehicle collision on the highway; heavy front and side damage.',               '2026-12-01 07:50+05:30', 150000.00,     0.00),
    (11, 'MC-2026-0011', 'MOTOR', 'OPEN',          'IN_SOUTH', 'INR', 11, 2, 2,    'Lakshmi Menon',       '+91 98450 13692', 'lakshmi.menon@example.com',   '2026-12-14', 'Indiranagar, Bengaluru',               'OWN_DAMAGE',   'Hit by an auto-rickshaw while parked; front left fender dented.',                     '2026-12-15 10:40+05:30',  20000.00,     0.00),
    (12, 'MC-2026-0012', 'MOTOR', 'UNDER_REVIEW',  'IN_NORTH', 'INR', 12, 1, 1,    'Rohan Iyer',          '+91 98100 45678', 'rohan.iyer@example.com',      '2026-12-02', 'Outer Ring Road, Munirka, New Delhi',  'OWN_DAMAGE',   'Rear-ended by a bus at a red light; boot lid, rear bumper and both tail lamps damaged.', '2026-12-02 19:30+05:30',  70000.00,     0.00),
    (13, 'MC-2026-0013', 'MOTOR', 'UNDER_REVIEW',  'IN_SOUTH', 'INR', 13, 2, 2,    'Karthik Subramanian', '+91 98400 75231', 'karthik.s@example.com',       '2026-11-27', 'Anna Salai, Chennai',                  'OWN_DAMAGE',   'Collided with a two-wheeler; bonnet and right headlamp damaged.',                     '2026-11-27 21:10+05:30',  55000.00,     0.00),
    (14, 'MC-2026-0014', 'MOTOR', 'AWAITING_INFO', 'IN_EAST',  'INR', 14, 2, 4,    'Ritu Banerjee',       '+91 98300 61842', 'ritu.banerjee@example.com',   '2026-11-21', 'Salt Lake Sector V, Kolkata',          'OWN_DAMAGE',   'Engine damaged after driving through a flooded street.',                              '2026-11-22 09:15+05:30',  90000.00,     0.00),
    (15, 'MC-2026-0015', 'MOTOR', 'APPROVED',      'IN_SOUTH', 'INR', 15, 2, 2,    'Suresh Reddy',        '+91 98490 37165', 'suresh.reddy@example.com',    '2026-11-08', 'HITEC City, Hyderabad',                'OWN_DAMAGE',   'Collision at a junction; both drivers partly at fault.',                              '2026-11-09 13:00+05:30',  35000.00,     0.00),
    (16, 'MC-2026-0016', 'MOTOR', 'SETTLED',       'IN_EAST',  'INR', 16, 2, 4,    'Ananth Ghosh',        '+91 98310 28470', 'ananth.ghosh@example.com',    '2026-10-05', 'Park Street, Kolkata',                 'OWN_DAMAGE',   'Side mirror and front door damaged by a reversing van.',                              '2026-10-06 11:30+05:30',  22000.00, 22000.00),
    (17, 'MC-2026-0017', 'MOTOR', 'CLOSED',        'IN_SOUTH', 'INR', 17, 2, 2,    'Divya Pillai',        '+91 98470 51936', 'divya.pillai@example.com',    '2026-08-19', 'MG Road, Kochi',                       'OWN_DAMAGE',   'Hail damage to roof and bonnet.',                                                     '2026-08-20 08:45+05:30',  30000.00, 30000.00),
    (18, 'PC-2026-0001', 'PROPERTY', 'UNDER_REVIEW', 'IN_WEST', 'INR', 18, 2, null, 'Farhan Shaikh',      '+91 98190 84213', 'farhan.shaikh@example.com',   '2026-11-24', 'Flat 402, Kurla West, Mumbai',         'WATER_DAMAGE', 'Burst pipe in the flat above; ceiling and flooring damaged.',                         '2026-11-25 10:20+05:30', 120000.00,     0.00),
    (19, 'PC-2026-0002', 'PROPERTY', 'OPEN',       'IN_SOUTH', 'INR', 19, 2, null, 'Gayathri Raman',      '+91 98410 67328', 'gayathri.raman@example.com',  '2026-12-10', 'Adyar, Chennai',                       'FIRE',         'Kitchen fire; cabinets and appliances destroyed.',                                    '2026-12-11 16:05+05:30', 250000.00,     0.00),
    (20, 'MC-2026-0020', 'MOTOR', 'UNDER_REVIEW',  'SG',       'SGD', 20, 3, 5,    'Tan Wei Ming',        '+65 9123 4567',   'weiming.tan@example.com',     '2026-11-29', 'Orchard Road, Singapore',              'OWN_DAMAGE',   'Low-speed collision in a car park; front bumper cracked.',                            '2026-11-30 09:00+08:00',   4200.00,     0.00),
    (21, 'MC-2026-0021', 'MOTOR', 'APPROVED',      'SG',       'SGD', 21, 3, 5,    'Priya Nathan',        '+65 9876 5432',   'priya.nathan@example.com',    '2026-11-12', 'Jurong West, Singapore',               'OWN_DAMAGE',   'Rear door dented by a shopping trolley; paint damage.',                               '2026-11-13 14:20+08:00',   2300.00,     0.00),
    (22, 'MC-2026-0022', 'MOTOR', 'UNDER_REVIEW',  'AE',       'AED', 22, 3, 6,    'Omar Haddad',         '+971 50 123 4567', 'omar.haddad@example.com',    '2026-12-01', 'Sheikh Zayed Road, Dubai',             'OWN_DAMAGE',   'Rear-end collision in slow traffic; rear bumper and boot lid damaged.',               '2026-12-01 20:15+04:00',   9000.00,     0.00),
    (23, 'MC-2026-0023', 'MOTOR', 'OPEN',          'AE',       'AED', 23, 3, 6,    'Aisha Rahman',        '+971 55 987 6543', 'aisha.rahman@example.com',   '2026-12-13', 'Al Barsha, Dubai',                     'OWN_DAMAGE',   'Scratched by a passing vehicle while parked.',                                        '2026-12-14 11:00+04:00',   3000.00,     0.00),
    (24, 'MC-2026-0024', 'MOTOR', 'AWAITING_INFO', 'IN_EAST',  'INR', 24, 3, null, 'Bikash Das',          '+91 98360 42751', 'bikash.das@example.com',      '2026-11-16', 'Howrah, West Bengal',                  'THEFT',        'Vehicle stolen overnight from outside the residence.',                                '2026-11-17 07:30+05:30',      0.00,     0.00),
    (25, 'PC-2026-0003', 'PROPERTY', 'CLOSED',     'IN_NORTH', 'INR', 25, 3, null, 'Harpreet Gill',       '+91 98140 36925', 'harpreet.gill@example.com',   '2026-07-30', 'Model Town, Ludhiana',                 'WATER_DAMAGE', 'Monsoon flooding damaged ground-floor furniture.',                                    '2026-07-31 10:00+05:30',  85000.00, 85000.00);

update claim set updated_by = assigned_adjuster_id;

insert into repair_estimate (claim_id, repairer_id, amount, description, received_at) values
    (2,  3,  38000.00, 'Replace left front and rear door skins; repaint.',                                  '2026-12-01 10:00+05:30'),
    (4,  3,  60000.00, 'Replace front bumper and radiator; align headlamps.',                               '2026-11-13 12:00+05:30'),
    (5,  1,  45000.00, 'Repaint right-side doors; replace door moulding.',                                  '2026-10-25 15:00+05:30'),
    (7,  3,  20000.00, 'Replace windscreen and recalibrate rain sensor.',                                   '2026-09-16 11:00+05:30'),
    (8,  1,  47000.00, 'Replace bonnet and front bumper; repair grille.',                                   '2026-12-05 10:30+05:30'),
    (9,  3,  28500.00, 'Replace tailgate and two rear parking sensors.',                                    '2026-11-08 09:45+05:30'),
    (10, 1, 180000.00, 'Replace bonnet, both front fenders, radiator support and front airbags.',            '2026-12-04 16:20+05:30'),
    (12, 1,  62000.00, 'Initial estimate: boot lid and rear bumper.',                                       '2026-12-04 11:00+05:30'),
    (12, 1,  85000.00, 'Revised after strip-down: boot lid, rear bumper, both tail lamps and rear panel.',   '2026-12-09 14:30+05:30'),
    (13, 2,  52000.00, 'Replace bonnet and right headlamp.',                                                '2026-11-30 10:10+05:30'),
    (14, 4,  95000.00, 'Engine overhaul after water ingress.',                                              '2026-11-26 12:40+05:30'),
    (15, 2,  80000.00, 'Replace front bumper, bonnet and left fender.',                                     '2026-11-11 15:30+05:30'),
    (16, 4,  24000.00, 'Replace left mirror; repair and repaint front door.',                               '2026-10-08 10:00+05:30'),
    (17, 2,  32000.00, 'Paintless dent repair on roof and bonnet.',                                         '2026-08-23 09:30+05:30'),
    (20, 5,   3900.00, 'Replace front bumper cover; repaint.',                                              '2026-12-02 10:00+08:00'),
    (21, 5,   2800.00, 'Repair and repaint rear left door.',                                                '2026-11-15 11:20+08:00'),
    (22, 6,  12500.00, 'Replace rear bumper and boot lid; repaint.',                                        '2026-12-04 13:00+04:00');

insert into assessment (claim_id, liability, liability_percent, approved_amount, reserve_amount, reserve_reason, acknowledged_warnings, notes, created_by, created_at) values
    (4,  'ACCEPT',  100, 60000.00, 60000.00, null,                                              '{}',                  'Damage consistent with the incident report.',                                              1, '2026-11-14 11:00+05:30'),
    (5,  'ACCEPT',  100, 45000.00, 42500.00, 'Reserve set to the payable amount after excess.', '{}',                  null,                                                                                       1, '2026-10-26 12:00+05:30'),
    (6,  'DECLINE',   0,     0.00,     0.00, 'Released: loss not covered by the policy.',       '{LOSS_NOT_COVERED}',  'Third-party-only policy does not cover damage to the policyholder''s own vehicle.',         1, '2026-11-28 10:00+05:30'),
    (7,  'ACCEPT',  100, 20000.00, 18000.00, 'Reserve set to the payable amount after excess.', '{}',                  null,                                                                                       1, '2026-09-17 10:00+05:30'),
    (15, 'PARTIAL',  50, 80000.00, 35000.00, 'Shared fault: 50% liability, net of excess.',     '{}',                  'Police report records both drivers as partly at fault.',                                   2, '2026-11-12 15:00+05:30'),
    (16, 'ACCEPT',  100, 24000.00, 22000.00, 'Reserve set to the payable amount after excess.', '{}',                  null,                                                                                       2, '2026-10-09 10:00+05:30'),
    (17, 'ACCEPT',  100, 32000.00, 30000.00, 'Reserve set to the payable amount after excess.', '{}',                  null,                                                                                       2, '2026-08-24 10:00+05:30'),
    (21, 'ACCEPT',  100,  2800.00,  2300.00, 'Reserve set to the payable amount after excess.', '{}',                  null,                                                                                       3, '2026-11-16 10:00+08:00'),
    (25, 'ACCEPT',  100, 95000.00, 85000.00, 'Reserve set to the payable amount after excess.', '{}',                  'Loss adjuster''s report confirms flood damage.',                                           3, '2026-08-03 10:00+05:30');

insert into payment (claim_id, amount, payee, paid_at, created_by) values
    (5,  42500.00, 'Sharma Auto Works',      '2026-11-04 12:00+05:30', 1),
    (7,  18000.00, 'Western Express Garage', '2026-09-27 12:00+05:30', 1),
    (16, 22000.00, 'Speedline Motors',       '2026-10-18 12:00+05:30', 2),
    (17, 30000.00, 'Coastal Motors',         '2026-09-01 12:00+05:30', 2),
    (25, 85000.00, 'Harpreet Gill',          '2026-08-12 12:00+05:30', 3);

-- Every claim starts with a registration entry.
insert into status_history (claim_id, from_status, to_status, reason, changed_by, changed_at)
select id, null, 'OPEN', 'Claim registered', null, reported_at from claim;

-- The path each claim took to reach its current stage, timed relative to when it was reported.
insert into status_history (claim_id, from_status, to_status, reason, changed_by, changed_at)
select c.id, p.from_status, p.to_status, p.reason, c.assigned_adjuster_id, c.reported_at + p.after
from claim c
join (values
    ('UNDER_REVIEW',  'OPEN',         'UNDER_REVIEW',  null, interval '1 day'),
    ('AWAITING_INFO', 'OPEN',         'UNDER_REVIEW',  null, interval '1 day'),
    ('AWAITING_INFO', 'UNDER_REVIEW', 'AWAITING_INFO', null, interval '3 days'),
    ('APPROVED',      'OPEN',         'UNDER_REVIEW',  null, interval '1 day'),
    ('APPROVED',      'UNDER_REVIEW', 'APPROVED',      null, interval '5 days'),
    ('DECLINED',      'OPEN',         'UNDER_REVIEW',  null, interval '1 day'),
    ('DECLINED',      'UNDER_REVIEW', 'DECLINED',      'Third-party-only policy; damage to the policyholder''s own vehicle is not covered.', interval '2 days'),
    ('SETTLED',       'OPEN',         'UNDER_REVIEW',  null, interval '1 day'),
    ('SETTLED',       'UNDER_REVIEW', 'APPROVED',      null, interval '5 days'),
    ('SETTLED',       'APPROVED',     'SETTLED',       null, interval '12 days'),
    ('CLOSED',        'OPEN',         'UNDER_REVIEW',  null, interval '1 day'),
    ('CLOSED',        'UNDER_REVIEW', 'APPROVED',      null, interval '5 days'),
    ('CLOSED',        'APPROVED',     'SETTLED',       null, interval '12 days'),
    ('CLOSED',        'SETTLED',      'CLOSED',        null, interval '15 days')
) as p (current_status, from_status, to_status, reason, after) on p.current_status = c.status;

insert into repairer_message (claim_id, repairer_id, direction, body, delivery_status, attempts, next_attempt_at, last_error, idempotency_key, created_by, created_at, delivered_at) values
    (12, 1, 'OUTBOUND', 'Please share photos of the rear panel before starting any repairs.',
         'DELIVERED', 1, null, null, 'seed-mc-2026-0012-1', 1, '2026-12-05 10:00:00+05:30', '2026-12-05 10:00:02+05:30'),
    (12, 1, 'INBOUND',  'Photos uploaded. The strip-down shows the rear panel also needs replacing; revised estimate sent.',
         'RECEIVED', 0, null, null, null, null, '2026-12-09 14:25:00+05:30', null),
    (14, 4, 'OUTBOUND', 'Can you confirm whether the engine can be repaired rather than replaced?',
         'FAILED', 5, null, 'Repairer system unavailable', 'seed-mc-2026-0014-1', 2, '2026-11-27 09:00:00+05:30', null);

-- Explicit ids were used above, so move each identity past them.
select setval(pg_get_serial_sequence('adjuster', 'id'), (select max(id) from adjuster));
select setval(pg_get_serial_sequence('repairer', 'id'), (select max(id) from repairer));
select setval(pg_get_serial_sequence('policy', 'id'), (select max(id) from policy));
select setval(pg_get_serial_sequence('claim', 'id'), (select max(id) from claim));
