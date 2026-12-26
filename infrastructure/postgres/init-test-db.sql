-- Runs once when the PostGIS container initialises: creates the integration-test database.
CREATE DATABASE ridefinder_test;
\connect ridefinder_test
CREATE EXTENSION IF NOT EXISTS postgis;
CREATE EXTENSION IF NOT EXISTS pgcrypto;
