package com.lwx.iosanimalbackend.animal;

import com.lwx.iosanimalbackend.auth.AuthService;
import com.lwx.iosanimalbackend.common.ApiResponse;
import com.lwx.iosanimalbackend.common.BaseApiController;
import com.lwx.iosanimalbackend.store.AppStore;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/animals")
public class AnimalController extends BaseApiController {

    public AnimalController(AuthService authService, AppStore store) {
        super(authService, store);
    }

    @GetMapping
    public ApiResponse<List<AppStore.Animal>> list(@RequestHeader("Authorization") String authorization) {
        requireUserId(authorization);
        return ApiResponse.ok(store.animalCatalog);
    }

    @PostMapping("/select")
    public ApiResponse<CurrentAnimalResponse> select(
            HttpServletRequest request,
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestBody SelectAnimalRequest body
    ) {
        requireIdempotencyKey(request.getMethod(), request.getRequestURI(), idempotencyKey);
        long userId = requireUserId(authorization);
        store.userCurrentAnimal.put(userId, body.animalId());
        store.persist();
        AppStore.Animal animal = findAnimal(body.animalId());
        return ApiResponse.ok(new CurrentAnimalResponse(animal.id(), animal.name(), animal.symbol()));
    }

    @GetMapping("/current")
    public ApiResponse<CurrentAnimalResponse> current(@RequestHeader("Authorization") String authorization) {
        long userId = requireUserId(authorization);
        Long animalId = store.userCurrentAnimal.get(userId);
        if (animalId == null) {
            return ApiResponse.ok(null);
        }
        AppStore.Animal animal = findAnimal(animalId);
        return ApiResponse.ok(new CurrentAnimalResponse(animal.id(), animal.name(), animal.symbol()));
    }

    private AppStore.Animal findAnimal(long id) {
        return store.animalCatalog.stream().filter(it -> it.id() == id).findFirst().orElse(store.animalCatalog.get(0));
    }

    public record SelectAnimalRequest(long animalId) {
    }

    public record CurrentAnimalResponse(long id, String name, String symbol) {
    }
}
