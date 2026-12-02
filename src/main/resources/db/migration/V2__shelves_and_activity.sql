alter table books add column status varchar(8) not null default 'PLANNED';
alter table books add column finished_at timestamptz;
alter table books add column page_count integer;
alter table books add column progress_page integer;
alter table books add column progress_total_pages integer;

update books set status = 'READING' where progress_updated_at is not null;

create table reading_activity (
    id uuid primary key,
    user_id uuid not null references users (id) on delete cascade,
    book_id uuid references books (id) on delete set null,
    day date not null,
    pages integer not null,
    seconds integer not null,
    unique (user_id, book_id, day)
);

create index reading_activity_user_day_idx on reading_activity (user_id, day);
