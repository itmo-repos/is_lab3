INSERT INTO is_lab2_coordinates (id, x, y) VALUES (901, 101, 0);

INSERT INTO is_lab2_person (id, name, eye_color, height, nationality)
VALUES (901, 'JMeter author', 'GREEN', 170, 'USA');

INSERT INTO is_lab2_discipline (id, name, practice_hours, labs_count)
VALUES (901, 'JMeter discipline', 10, 4);

INSERT INTO is_lab2_lab_work (id, name, coordinates_id, description, difficulty, discipline_id, minimal_point, author_id)
VALUES
    (901, 'Общая работа', 901, 'JMeter', 'HARD', 901, 10, 901),
    (902, 'На удаление', 901, 'JMeter', 'HARD', 901, 10, 901),
    (903, 'Сложность 1', 901, 'JMeter', 'INSANE', 901, 10, 901),
    (904, 'Сложность 2', 901, 'JMeter', 'INSANE', 901, 10, 901),
    (905, 'Сложность 3', 901, 'JMeter', 'INSANE', 901, 10, 901);
