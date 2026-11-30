package com.readnest.consumer;

import com.readnest.common.ApiException;
import com.readnest.common.AuthUser;
import com.readnest.library.LibraryDtos.LibraryView;
import com.readnest.library.LibraryService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Consumer-only features stored in MongoDB: saved (favourite) libraries.
 * Notice the mix: favourites live in MongoDB, the libraries themselves in SQLite.
 */
@RestController
@RequestMapping("/api/consumer")
public class ConsumerController {

    private final ConsumerRepository consumers;
    private final LibraryService libraries;

    public ConsumerController(ConsumerRepository consumers, LibraryService libraries) {
        this.consumers = consumers;
        this.libraries = libraries;
    }

    @GetMapping("/favourites")
    public List<LibraryView> favourites(@AuthenticationPrincipal AuthUser me) {
        return libraries.viewsByIds(load(me).getFavouriteLibraryIds());
    }

    /** Toggle: saves the library if not saved, removes it if already saved. Returns the saved ids. */
    @PostMapping("/favourites/{libraryId}")
    public List<Long> toggle(@AuthenticationPrincipal AuthUser me, @PathVariable Long libraryId) {
        Consumer c = load(me);
        List<Long> ids = c.getFavouriteLibraryIds();
        if (ids.contains(libraryId)) ids.remove(libraryId);
        else {
            libraries.getPublic(libraryId);   // throws 404 if it does not exist
            ids.add(libraryId);
        }
        consumers.save(c);
        return ids;
    }

    @GetMapping("/favourites/ids")
    public List<Long> favouriteIds(@AuthenticationPrincipal AuthUser me) {
        return load(me).getFavouriteLibraryIds();
    }

    private Consumer load(AuthUser me) {
        return consumers.findById(me.id()).orElseThrow(() -> ApiException.notFound("User not found"));
    }
}
