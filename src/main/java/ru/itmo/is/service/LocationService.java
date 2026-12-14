package ru.itmo.is.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.NotFoundException;
import java.util.List;
import ru.itmo.is.dto.LocationDto;
import ru.itmo.is.event.ChangeNotifier;
import ru.itmo.is.exception.ConflictException;
import ru.itmo.is.model.Location;
import ru.itmo.is.persistence.TransactionRunner;
import ru.itmo.is.repository.LocationRepository;
import ru.itmo.is.repository.PersonRepository;

@ApplicationScoped
public class LocationService {

    @Inject
    TransactionRunner transactions;

    @Inject
    LocationRepository repository;

    @Inject
    PersonRepository personRepository;

    @Inject
    UniquenessLock uniquenessLock;

    @Inject
    ChangeNotifier changes;

    public LocationDto create(LocationDto dto) {
        return transactions.run(() -> {
            uniquenessLock.acquire(UniquenessLock.Rule.UNNAMED_LOCATION);
            Location entity = new Location();
            fill(entity, dto);
            repository.save(entity);
            changes.changed("location");
            return toDto(entity);
        });
    }

    public LocationDto get(Long id) {
        return toDto(findOrThrow(id));
    }

    public List<LocationDto> list() {
        return repository.findAll().stream().map(this::toDto).toList();
    }

    public LocationDto update(Long id, LocationDto dto) {
        return transactions.run(() -> {
            uniquenessLock.acquire(UniquenessLock.Rule.UNNAMED_LOCATION);
            Location entity = findOrThrow(id);
            fill(entity, dto);
            changes.changed("location");
            return toDto(entity);
        });
    }

    public void delete(Long id) {
        transactions.run(() -> {
            uniquenessLock.acquire(UniquenessLock.Rule.PERSON);
            Location location = findOrThrow(id);
            if (personRepository.hasDuplicateAfterLocationRemoval(location)) {
                throw new ConflictException("Удаление локации приведёт к появлению людей с одинаковыми данными");
            }
            personRepository.findByLocation(location).forEach(person -> person.setLocation(null));
            repository.delete(location);
            changes.changed("location");
        });
    }

    private Location findOrThrow(Long id) {
        Location entity = repository.find(id);
        if (entity == null) {
            throw new NotFoundException("Location " + id + " не найдена");
        }
        return entity;
    }

    private void fill(Location entity, LocationDto dto) {
        String name = dto.name() == null || dto.name().isBlank() ? null : dto.name();
        if (name == null && repository.hasOtherUnnamed(entity.getId(), dto.x(), dto.y())) {
            throw new ConflictException("Локация без названия с такими координатами уже существует");
        }
        entity.setX(dto.x());
        entity.setY(dto.y());
        entity.setName(name);
    }

    public LocationDto toDto(Location entity) {
        return new LocationDto(entity.getId(), entity.getX(), entity.getY(), entity.getName());
    }
}
