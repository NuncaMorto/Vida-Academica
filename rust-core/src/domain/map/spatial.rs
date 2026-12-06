use std::cmp::Ordering;

use rstar::{AABB, RTree, RTreeObject};

use super::overlay::LoadedFeature;
use super::types::{MapHit, MapLayer};

#[derive(Debug, Clone)]
struct SpatialEntry {
    feature_idx: usize,
    envelope: AABB<[f64; 2]>,
}

impl RTreeObject for SpatialEntry {
    type Envelope = AABB<[f64; 2]>;

    fn envelope(&self) -> Self::Envelope {
        self.envelope
    }
}

#[derive(Debug, Clone)]
pub struct CampusSpatialIndex {
    tree: RTree<SpatialEntry>,
}

impl CampusSpatialIndex {
    pub fn build(features: &[LoadedFeature]) -> Self {
        let entries: Vec<SpatialEntry> = features
            .iter()
            .enumerate()
            .filter(|(_, feat)| {
                matches!(
                    feat.info.layer,
                    MapLayer::Poi
                        | MapLayer::Room
                        | MapLayer::Building
                        | MapLayer::CampusZone
                        | MapLayer::BusRoute
                )
            })
            .map(|(idx, feat)| {
                let b = feat.info.bounds;
                SpatialEntry {
                    feature_idx: idx,
                    envelope: AABB::from_corners(
                        [f64::from(b.min_x), f64::from(b.min_y)],
                        [f64::from(b.max_x), f64::from(b.max_y)],
                    ),
                }
            })
            .collect();
        Self {
            tree: RTree::bulk_load(entries),
        }
    }

    /// Executa `hit_test` com prioridade estrita `Poi -> Room -> Building -> CampusZone -> BusRoute`.
    pub fn hit_test(
        &self,
        features: &[LoadedFeature],
        map_x: f32,
        map_y: f32,
        active_floor: i32,
        zoom: f32,
    ) -> Option<MapHit> {
        if !map_x.is_finite() || !map_y.is_finite() {
            return None;
        }
        let x = f64::from(map_x);
        let y = f64::from(map_y);
        let finite_zoom = if zoom.is_finite() { zoom } else { 1.0 };
        let safe_zoom = finite_zoom.max(0.15);
        // Em zoom interno (>= 1.0), mantém raio enxuto para não cobrir salas vizinhas.
        // Em zoom geral (< 1.0), expande proporcionalmente ao tamanho visual do marcador em dp.
        let poi_radius_m = if finite_zoom >= 1.0 {
            f64::from((10.0 / safe_zoom).clamp(1.5, 2.5))
        } else {
            f64::from((12.0 / safe_zoom).clamp(2.5, 22.0))
        };
        let bus_route_radius_m = if finite_zoom >= 1.0 {
            f64::from((10.0 / safe_zoom).clamp(2.0, 4.5))
        } else {
            f64::from((8.0 / safe_zoom).clamp(4.5, 16.0))
        };
        let search_radius_m = poi_radius_m.max(bus_route_radius_m);
        let search_box = AABB::from_corners(
            [x - search_radius_m, y - search_radius_m],
            [x + search_radius_m, y + search_radius_m],
        );

        let mut best_poi: Option<(usize, f64)> = None;
        let mut best_room: Option<(usize, f64)> = None;
        let mut best_building: Option<(usize, f64)> = None;
        let mut best_zone: Option<(usize, f64)> = None;
        let mut best_bus_route: Option<(usize, f64)> = None;

        for entry in self.tree.locate_in_envelope_intersecting(search_box) {
            let feat = &features[entry.feature_idx];
            if finite_zoom < feat.info.min_zoom {
                continue;
            }
            match feat.info.layer {
                MapLayer::Poi => {
                    if let Some(fl) = feat.info.floor
                        && fl != active_floor
                    {
                        continue;
                    }
                    let dist = match &feat.geometry {
                        super::projection::ProjectedGeometry::Point(pt) => {
                            let dx = x - pt.x();
                            let dy = y - pt.y();
                            (dx * dx + dy * dy).sqrt()
                        }
                        _ => {
                            if feat.geometry.contains_point(x, y) {
                                0.0
                            } else {
                                f64::INFINITY
                            }
                        }
                    };
                    if dist <= poi_radius_m
                        && best_poi.as_ref().is_none_or(|(_, best_d)| dist < *best_d)
                    {
                        best_poi = Some((entry.feature_idx, dist));
                    }
                }
                MapLayer::Room => {
                    if let Some(fl) = feat.info.floor
                        && fl != active_floor
                    {
                        continue;
                    }
                    if feat.geometry.contains_point(x, y)
                        && best_room.as_ref().is_none_or(|(_, area)| {
                            feat.area_m2.partial_cmp(area) == Some(Ordering::Less)
                        })
                    {
                        best_room = Some((entry.feature_idx, feat.area_m2));
                    }
                }
                MapLayer::Building => {
                    if feat.geometry.contains_point(x, y)
                        && best_building.as_ref().is_none_or(|(_, area)| {
                            feat.area_m2.partial_cmp(area) == Some(Ordering::Less)
                        })
                    {
                        best_building = Some((entry.feature_idx, feat.area_m2));
                    }
                }
                MapLayer::CampusZone
                    if feat.geometry.contains_point(x, y)
                        && best_zone.as_ref().is_none_or(|(_, area)| {
                            feat.area_m2.partial_cmp(area) == Some(Ordering::Less)
                        }) =>
                {
                    best_zone = Some((entry.feature_idx, feat.area_m2));
                }
                MapLayer::BusRoute => {
                    if let super::projection::ProjectedGeometry::Polyline(lines) = &feat.geometry {
                        let mut min_dist_sq = f64::INFINITY;
                        for line in lines {
                            for seg in line.0.windows(2) {
                                let d_sq = super::projection::point_to_segment_distance_sq(
                                    x, y, seg[0].x, seg[0].y, seg[1].x, seg[1].y,
                                );
                                if d_sq < min_dist_sq {
                                    min_dist_sq = d_sq;
                                }
                            }
                        }
                        let dist = min_dist_sq.sqrt();
                        if dist <= bus_route_radius_m
                            && best_bus_route
                                .as_ref()
                                .is_none_or(|(_, best_d)| dist < *best_d)
                        {
                            best_bus_route = Some((entry.feature_idx, dist));
                        }
                    }
                }
                _ => {}
            }
        }

        if let Some((idx, dist)) = best_poi {
            return Some(MapHit {
                feature: features[idx].info.clone(),
                distance_m: dist as f32,
            });
        }
        if let Some((idx, _)) = best_room {
            return Some(MapHit {
                feature: features[idx].info.clone(),
                distance_m: 0.0,
            });
        }
        if let Some((idx, _)) = best_building {
            return Some(MapHit {
                feature: features[idx].info.clone(),
                distance_m: 0.0,
            });
        }
        if let Some((idx, _)) = best_zone {
            return Some(MapHit {
                feature: features[idx].info.clone(),
                distance_m: 0.0,
            });
        }
        if let Some((idx, dist)) = best_bus_route {
            return Some(MapHit {
                feature: features[idx].info.clone(),
                distance_m: dist as f32,
            });
        }

        None
    }
}
