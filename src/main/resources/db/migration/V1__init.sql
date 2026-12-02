create table users (
    id uuid primary key,
    username varchar(32) not null unique,
    password_hash varchar(100) not null,
    created_at timestamptz not null
);

create table auth_sessions (
    id uuid primary key,
    user_id uuid not null references users (id) on delete cascade,
    token_hash varchar(64) not null unique,
    created_at timestamptz not null,
    expires_at timestamptz not null
);

create table books (
    id uuid primary key,
    owner_id uuid not null references users (id) on delete cascade,
    title varchar(500) not null,
    author varchar(500),
    format varchar(8) not null,
    size_bytes bigint not null,
    sha256 varchar(64) not null,
    cover_type varchar(32),
    created_at timestamptz not null,
    updated_at timestamptz not null,
    progress_locator text,
    progress_percentage double precision,
    progress_updated_at timestamptz,
    progress_device varchar(100),
    unique (owner_id, sha256)
);

create index books_owner_idx on books (owner_id);
