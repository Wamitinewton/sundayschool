-- Default password: Sunday@2024 (bcrypt strength 12). Change before any production deployment.
INSERT INTO admin (email, password_hash, name)
VALUES (
    'admin@sundayschool.com',
    '$2a$12$wl.SGY/rG6YHjExM4ya/aucjXqP3B5Xh08qHBtdF6y6X6jtlipJoO',
    'Admin'
);
