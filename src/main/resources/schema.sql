CREATE TABLE IF NOT EXISTS subscriptions (
    email VARCHAR PRIMARY KEY,
    phone VARCHAR(16) NOT NULL,
    owner_name VARCHAR NOT NULL,
    sub_type VARCHAR(9) NOT NULL CHECK (sub_type IN ('USER', 'CORPORATE')),
    plan_name VARCHAR NOT NULL,
    base_price DECIMAL(19, 2) NOT NULL CHECK (base_price > 0),
    balance DECIMAL(19, 2) NOT NULL CHECK (balance >= 0),
    licenses_count INTEGER NOT NULL CHECK (licenses_count > 0),
    promo_code VARCHAR,
    promo_discount INTEGER CHECK (promo_discount BETWEEN 0 AND 100),
    promo_expiration DATE,
    CHECK (sub_type = 'CORPORATE' OR licenses_count = 1),
    CHECK ((promo_code IS NULL AND promo_discount IS NULL AND promo_expiration IS NULL)
        OR (promo_code IS NOT NULL AND promo_discount IS NOT NULL AND promo_expiration IS NOT NULL))
);

CREATE TABLE IF NOT EXISTS subscription_options (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    subscription_email VARCHAR NOT NULL REFERENCES subscriptions(email),
    option_name VARCHAR NOT NULL,
    option_price DECIMAL(19, 2) NOT NULL CHECK (option_price >= 0),
    rental_minutes INTEGER NOT NULL CHECK (rental_minutes > 0)
);

CREATE TABLE IF NOT EXISTS additional_promos (
    subscription_email VARCHAR NOT NULL REFERENCES subscriptions(email),
    promo_order INTEGER NOT NULL CHECK (promo_order > 0),
    promo_code VARCHAR NOT NULL,
    promo_discount INTEGER NOT NULL CHECK (promo_discount BETWEEN 0 AND 100),
    promo_expiration DATE NOT NULL,
    PRIMARY KEY (subscription_email, promo_order)
);
