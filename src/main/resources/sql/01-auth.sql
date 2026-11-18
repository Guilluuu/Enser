INSERT INTO permissions(id, resource, action)
VALUES ('toilet:read', 'toilet', 'read'),
       ('toilet:create', 'toilet', 'create'),
       ('toilet:update', 'toilet', 'update'),
       ('toilet:delete', 'toilet', 'delete'),
       ('review:read', 'review', 'read'),
       ('review:create', 'review', 'create'),
       ('review:update', 'review', 'update'),
       ('review:delete', 'review', 'delete'),
       ('toilet_image:create', 'toilet_image', 'create'),
       ('toilet_image:delete', 'toilet_image', 'delete'),
       ('users:read', 'users', 'read'),
       ('users:create', 'users', 'create'),
       ('users:update', 'users', 'update'),
       ('users:delete', 'users', 'delete'),
       ('achievement:read', 'achievement', 'read')
ON CONFLICT DO NOTHING;

INSERT INTO roles(rolename)
VALUES ('ADMIN'),
       ('USER')
ON CONFLICT DO NOTHING;

INSERT INTO role_hierarchy(role, includes)
VALUES ('ADMIN', 'USER')
ON CONFLICT DO NOTHING;

INSERT INTO role_permissions(role, permission)
VALUES ('USER', 'toilet:read'),
       ('USER', 'toilet:create'),
       ('USER', 'review:read'),
       ('USER', 'review:create'),
       ('USER', 'review:update'),
       ('USER', 'toilet_image:create'),
       ('USER', 'users:read'),
       ('USER', 'achievement:read'),
       ('ADMIN', 'toilet:update'),
       ('ADMIN', 'toilet:delete'),
       ('ADMIN', 'review:delete'),
       ('ADMIN', 'toilet_image:delete'),
       ('ADMIN', 'users:create'),
       ('ADMIN', 'users:update'),
       ('ADMIN', 'users:delete')
ON CONFLICT DO NOTHING;