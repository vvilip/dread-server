alter table books add column private_book boolean not null default false;
alter table books add column rating integer check (rating between 1 and 5);
alter table reader_states add column rating integer check (rating between 1 and 5);
