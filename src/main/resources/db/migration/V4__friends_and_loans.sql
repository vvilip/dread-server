create table friendships (
    id uuid primary key,
    requester_id uuid not null references users (id) on delete cascade,
    addressee_id uuid not null references users (id) on delete cascade,
    status varchar(8) not null,
    created_at timestamptz not null,
    accepted_at timestamptz,
    check (requester_id <> addressee_id)
);

create unique index friendships_pair_idx
    on friendships (least(requester_id, addressee_id), greatest(requester_id, addressee_id));
create index friendships_addressee_idx on friendships (addressee_id);

create table loans (
    id uuid primary key,
    owner_id uuid not null references users (id) on delete cascade,
    borrower_id uuid not null references users (id) on delete cascade,
    book_id uuid references books (id) on delete cascade,
    status varchar(8) not null,
    created_at timestamptz not null,
    accepted_at timestamptz,
    check (owner_id <> borrower_id)
);

create unique index loans_book_idx on loans (borrower_id, book_id) where book_id is not null;
create unique index loans_library_idx on loans (borrower_id, owner_id) where book_id is null;
create index loans_owner_idx on loans (owner_id);

create table reader_states (
    id uuid primary key,
    user_id uuid not null references users (id) on delete cascade,
    book_id uuid not null references books (id) on delete cascade,
    status varchar(8) not null default 'PLANNED',
    finished_at timestamptz,
    furthest_page integer,
    progress_locator text,
    progress_percentage double precision,
    progress_updated_at timestamptz,
    progress_device varchar(100),
    progress_page integer,
    progress_total_pages integer,
    unique (user_id, book_id)
);
