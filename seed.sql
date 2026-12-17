INSERT INTO events (name, starts_at) VALUES
  ('Rock Night',   now() + interval '10 days'),
  ('Jazz Evening', now() + interval '20 days'),
  ('Comedy Show',  now() + interval '30 days'),
  ('Opera Gala',   now() + interval '40 days'),
  ('Film Premiere',now() + interval '50 days');

-- 2400 seats per event, labels A-1 ... X-100
INSERT INTO seats (event_id, label, status)
SELECT e.id,
       chr(65 + (n - 1) / 100) || '-' || ((n - 1) % 100 + 1),
       'FREE'
FROM events e, generate_series(1, 2400) AS n;