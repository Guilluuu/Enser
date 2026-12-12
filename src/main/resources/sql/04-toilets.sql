INSERT INTO toilets(id, latitude, longitude, city, tier, average_stars, creator_id, has_golden_crown, created_at)
VALUES ('11111111-1111-1111-1111-111111111111', 42.8782, -8.5448, 'Santiago de Compostela', 'GOLD', 4.5, NULL, false, CURRENT_TIMESTAMP),
       ('22222222-2222-2222-2222-222222222222', 42.8805, -8.5456, 'Santiago de Compostela', 'SILVER', 3.0, NULL, false, CURRENT_TIMESTAMP),
       ('33333333-3333-3333-3333-333333333333', 43.3623, -8.4115, 'A Coruña', 'DIAMOND', 4.8, NULL, false, CURRENT_TIMESTAMP)
ON CONFLICT DO NOTHING;

-- Example reviews are inserted only when their authors already exist.
INSERT INTO reviews(id, user_id, toilet_id, stars, opinion_text, has_paper, is_accessible, smell_score, clean_score, has_mirror, has_dryer, has_showers, has_diaper_table, has_benches, created_at)
SELECT seed.id::uuid, seed.user_id::uuid, seed.toilet_id::uuid, seed.stars, seed.opinion_text, seed.has_paper, seed.is_accessible, seed.smell_score, seed.clean_score, seed.has_mirror, seed.has_dryer, seed.has_showers, seed.has_diaper_table, seed.has_benches, seed.created_at
FROM (VALUES ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', '00000000-0000-0000-0000-000000000001', '11111111-1111-1111-1111-111111111111', 5, 'Muy limpio y bien cuidado.', true, true, 4, 5, true, true, false, true, false, CURRENT_TIMESTAMP),
       ('bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb', '00000000-0000-0000-0000-000000000002', '11111111-1111-1111-1111-111111111111', 4, 'Buen baño en la alameda.', true, true, 3, 4, true, false, false, false, true, CURRENT_TIMESTAMP)) AS seed(id, user_id, toilet_id, stars, opinion_text, has_paper, is_accessible, smell_score, clean_score, has_mirror, has_dryer, has_showers, has_diaper_table, has_benches, created_at)
WHERE EXISTS (SELECT 1 FROM users u WHERE u.uuid = seed.user_id::uuid)
ON CONFLICT DO NOTHING;
