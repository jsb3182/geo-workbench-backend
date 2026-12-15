SELECT ST_AsBinary(geom)
FROM geo_features
WHERE ST_DWithin(geom, ST_GeomFromWKB(?, 5186), 0.5);
