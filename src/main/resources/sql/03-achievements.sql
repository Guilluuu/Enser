TRUNCATE achievements, user_achievements CASCADE;

INSERT INTO achievements(id, name, description, icon_url)
VALUES (1, 'FIRST_REVIEW', 'Escribe tu primera reseña', '/icons/first_review.png'),
       (2, 'REVIEWER_10', 'Escribe 10 reseñas', '/icons/reviewer_10.png'),
       (3, 'REVIEWER_50', 'Escribe 50 reseñas', '/icons/reviewer_50.png'),
       (4, 'PHOTOGRAPHER_5', 'Sube 5 fotos de baños', '/icons/photographer.png'),
       (5, 'EXPLORER_5', 'Visita baños en 5 ciudades distintas', '/icons/explorer.png');
