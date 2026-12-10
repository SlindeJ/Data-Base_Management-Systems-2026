-- Optional add-on for a database missing the four Checkpoint 3 analytics procedures.
-- Select your project database and run this file once as a user with CREATE ROUTINE.
-- Requires the tables from 01_create_tables.sql and MySQL 8.0.29+ or MariaDB.
-- Use the mysql or mariadb client to run this file so it understands DELIMITER.
-- Existing procedures are kept. These procedures read data using the caller's privileges.

DELIMITER $$

CREATE PROCEDURE IF NOT EXISTS MostRatedBook()
READS SQL DATA
SQL SECURITY INVOKER
BEGIN
    SELECT b.book_id, b.title, COUNT(r.rating) AS rating_count,
           ROUND(AVG(r.rating), 2) AS average_rating
    FROM book b
    JOIN rating r ON r.book_id = b.book_id
    GROUP BY b.book_id, b.title
    ORDER BY rating_count DESC, b.book_id
    LIMIT 10;
END$$

CREATE PROCEDURE IF NOT EXISTS TopRatedBooksByTag(IN p_tag_name VARCHAR(255))
READS SQL DATA
SQL SECURITY INVOKER
BEGIN
    SELECT b.book_id, b.title, ROUND(AVG(r.rating), 2) AS average_rating,
           COUNT(r.rating) AS rating_count
    FROM book b
    JOIN rating r ON r.book_id = b.book_id
    WHERE EXISTS (
        SELECT 1
        FROM book_tag bt
        JOIN tag t ON t.tag_id = bt.tag_id
        WHERE bt.book_id = b.book_id AND LOWER(t.tag_name) = LOWER(p_tag_name)
    )
    GROUP BY b.book_id, b.title
    ORDER BY average_rating DESC, rating_count DESC, b.book_id
    LIMIT 10;
END$$

CREATE PROCEDURE IF NOT EXISTS GetPopularAuthors()
READS SQL DATA
SQL SECURITY INVOKER
BEGIN
    SELECT a.author_id, a.author_name, COUNT(DISTINCT ba.book_id) AS total_books
    FROM author a
    JOIN book_author ba ON ba.author_id = a.author_id
    GROUP BY a.author_id, a.author_name
    ORDER BY total_books DESC, a.author_name, a.author_id
    LIMIT 10;
END$$

CREATE PROCEDURE IF NOT EXISTS BookRatingStatistics(IN p_book_id INT)
READS SQL DATA
SQL SECURITY INVOKER
BEGIN
    SELECT b.book_id, b.title, COUNT(r.rating) AS total_ratings,
           ROUND(AVG(r.rating), 2) AS average_rating,
           MIN(r.rating) AS lowest_rating, MAX(r.rating) AS highest_rating
    FROM book b
    LEFT JOIN rating r ON r.book_id = b.book_id
    WHERE b.book_id = p_book_id
    GROUP BY b.book_id, b.title;
END$$

DELIMITER ;
