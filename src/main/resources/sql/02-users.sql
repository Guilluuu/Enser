TRUNCATE users, user_roles CASCADE;

INSERT INTO users(uuid, username, password, email, points, level, created_at)
VALUES ('00000000-0000-0000-0000-000000000001', 'admin', '{noop}1234', 'admin@shitrun.com', 500, 4, CURRENT_DATE),
       ('00000000-0000-0000-0000-000000000002', 'user', '{noop}1234', 'user@shitrun.com', 20, 0, CURRENT_DATE);

INSERT INTO user_roles(uuid, role)
VALUES ('00000000-0000-0000-0000-000000000001', 'ADMIN'),
       ('00000000-0000-0000-0000-000000000002', 'USER');