package ru.itmo.is.dto;

public record ImportOperationDto(long id, Status status, String username, Integer addedCount,
                                 boolean fileAvailable) {
    public enum Status { SUCCEEDED, FAILED }
}
