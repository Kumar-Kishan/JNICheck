package io.github.jnicheck;

public final class Location {
    private final double latitude;
    private final double longitude;

    public Location(double latitude, double longitude) {
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Location other)) return false;
        return Double.doubleToLongBits(latitude) == Double.doubleToLongBits(other.latitude)
                && Double.doubleToLongBits(longitude) == Double.doubleToLongBits(other.longitude);
    }

    @Override
    public int hashCode() {
        int result = Double.hashCode(latitude);
        return 31 * result + Double.hashCode(longitude);
    }

    @Override
    public String toString() {
        return "Location{latitude=" + latitude + ", longitude=" + longitude + '}';
    }
}
