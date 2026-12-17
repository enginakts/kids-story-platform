package com.kidstory.backend.dto;

/** Mobil hesap işlemlerinin istekleri. Kurallar web ile ortaktır ve ProfileService içinde denetlenir. */
public final class AccountRequests {

    private AccountRequests() {
    }

    public record Name(String firstName, String lastName) {
    }

    public record Password(String currentPassword, String newPassword) {
    }

    /** confirmWord: "SİL". */
    public record Delete(String confirmWord, String password) {
    }
}
