WITH bounds AS (
    SELECT ST_TileEnvelope(?, ?, ?) AS box
), tile AS (
    SELECT id, ST_AsMVTGeom(ST_Transform(geom, 3857), box, 4096, 64, true) AS geom
    FROM geo_features, bounds
    WHERE geom && ST_Transform(box, 5186)
)
SELECT ST_AsMVT(tile, 'parcels', 4096, 'geom') FROM tile;
