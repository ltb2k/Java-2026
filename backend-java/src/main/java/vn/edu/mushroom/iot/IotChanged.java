package vn.edu.mushroom.iot;

/** Contains routing metadata only; clients fetch authorized data through REST. */
public record IotChanged(Integer roomId, String kind) {}
