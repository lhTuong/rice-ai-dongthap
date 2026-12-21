package vn.dongthap.riceai.common;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.PrecisionModel;

import java.math.BigDecimal;

/**
 * Helper tạo đối tượng JTS Point chuẩn SRID 4326 cho MySQL 8.0 Spatial.
 * Lưu ý quan trọng: Hibernate Spatial 6.x ánh xạ tọa độ JTS chuẩn GIS (x=longitude, y=latitude)
 * sang đúng thứ tự trục SRID 4326 của MySQL 8.0 (ST_Latitude=lat, ST_Longitude=lng).
 * Đã kiểm chứng trực tiếp bằng ST_Latitude / ST_Longitude / ST_Distance_Sphere ở Gate 1A.
 */
public final class SpatialUtils {

    public static final int SRID_WGS84 = 4326;
    private static final GeometryFactory GEOMETRY_FACTORY =
            new GeometryFactory(new PrecisionModel(), SRID_WGS84);

    private SpatialUtils() {
    }

    public static Point toPoint(BigDecimal latitude, BigDecimal longitude) {
        if (latitude == null || longitude == null) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Tọa độ vĩ độ/kinh độ không được để trống");
        }
        return toPoint(latitude.doubleValue(), longitude.doubleValue());
    }

    public static Point toPoint(double latitude, double longitude) {
        if (latitude < -90.0 || latitude > 90.0 || longitude < -180.0 || longitude > 180.0) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Tọa độ GPS nằm ngoài phạm vi hợp lệ");
        }
        Point point = GEOMETRY_FACTORY.createPoint(new Coordinate(longitude, latitude));
        point.setSRID(SRID_WGS84);
        return point;
    }
}
