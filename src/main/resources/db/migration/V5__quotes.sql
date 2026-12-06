create table quotes (
    id uuid primary key,
    user_id uuid not null references users (id) on delete cascade,
    book_id uuid references books (id) on delete set null,
    book_title varchar(500) not null,
    book_author varchar(500),
    text text not null,
    note text,
    anchor varchar(4000) not null,
    page integer,
    percentage double precision,
    created_at timestamptz not null,
    updated_at timestamptz not null
);

create index quotes_user_created_idx on quotes (user_id, created_at desc);
create index quotes_book_idx on quotes (book_id);
