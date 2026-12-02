alter table books add column furthest_page integer;
update books set furthest_page = progress_page where progress_page is not null;
